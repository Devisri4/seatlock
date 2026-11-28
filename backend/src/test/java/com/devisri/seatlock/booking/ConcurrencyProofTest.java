package com.devisri.seatlock.booking;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.IntFunction;
import java.util.stream.Collectors;

import com.devisri.seatlock.TestData;
import com.devisri.seatlock.payment.Signatures;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;

import static com.devisri.seatlock.TestData.newGuest;
import static com.devisri.seatlock.TestData.newKey;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * The proof behind SeatLock: 500 requests hit one seat at the same moment, over real HTTP, and exactly one booking
 * comes out. Each test attacks a different line of defence:
 * <ol>
 *   <li>500 guests race to lock the seat: the atomic Redis lock lets one through.</li>
 *   <li>The lock holder fires 500 checkouts with different keys (Redis lets them all pass): the booking_seats
 *       primary key allows one active booking.</li>
 *   <li>One payment is reported 500 times: the conditional "claim the payment" update applies it once.</li>
 *   <li>250 webhooks + 250 browser reports of the same payment at once: still one confirmation, one ticket.</li>
 * </ol>
 * Runs on H2 + in-memory holds ({@link H2ConcurrencyProofTest}) and on Postgres + Redis
 * ({@link PostgresRedisConcurrencyProofTest}, CI).
 */
abstract class ConcurrencyProofTest {

    static final int REQUESTS = 500;
    static final String GATEWAY_SECRET = "seatlock-simulated-gateway";

    private static final Logger log = LoggerFactory.getLogger(ConcurrencyProofTest.class);

    @Autowired
    private TestRestTemplate rest;

    @Autowired
    private JdbcTemplate jdbc;

    private TestData data;
    private long show;
    private long seat;

    @BeforeEach
    void oneShowWithOneSeat() {
        data = new TestData(jdbc, rest);
        data.emptyTables();
        show = data.show("Sold Out Premiere");
        seat = data.seat(show, "A", 1, 40_000);
    }

    @Test
    void fiveHundredGuestsRaceForOneSeatAndExactlyOneBooksIt() throws Exception {
        List<String> outcomes = race(i -> () -> {
            String guest = newGuest();
            ResponseEntity<JsonNode> lock = data.lock(show, guest, seat);
            if (lock.getStatusCode().value() != 200) {
                return "lock " + lock.getStatusCode().value();
            }
            String reference = data.checkout(show, guest, newKey(), seat).getBody().get("booking").get("reference").asText();
            return "paid " + data.pay(guest, reference).getBody().get("outcome").asText();
        });

        assertThat(count(outcomes)).containsExactlyInAnyOrderEntriesOf(Map.of("paid CONFIRMED", 1L, "lock 409", 499L));
        assertExactlyOneConfirmedBooking();
    }

    @Test
    void evenIfRedisLetsEveryCheckoutThroughTheDatabaseAllowsOneActiveBooking() throws Exception {
        String guest = newGuest();
        data.lock(show, guest, seat);

        List<String> outcomes = race(i -> () ->
                "checkout " + data.checkout(show, guest, newKey(), seat).getStatusCode().value());

        assertThat(count(outcomes)).containsExactlyInAnyOrderEntriesOf(Map.of("checkout 201", 1L, "checkout 409", 499L));
        assertThat(data.count("select count(*) from bookings")).isEqualTo(1);
        assertThat(data.count("select count(*) from booking_seats where seat_id = ?", seat)).isEqualTo(1);
    }

    @Test
    void onePaymentReportedFiveHundredTimesConfirmsOnce() throws Exception {
        String orderId = pendingBookingOrder();
        String signature = Signatures.hmacSha256Hex(orderId + "|pay_ONCE", GATEWAY_SECRET);

        List<String> outcomes = race(i -> () -> verify(orderId, "pay_ONCE", signature));

        assertThat(count(outcomes)).containsExactlyInAnyOrderEntriesOf(Map.of("CONFIRMED", 1L, "ALREADY_CONFIRMED", 499L));
        assertExactlyOneConfirmedBooking();
    }

    @Test
    void webhooksAndBrowserReportsOfTheSamePaymentArrivingTogetherConfirmOnce() throws Exception {
        String orderId = pendingBookingOrder();
        String signature = Signatures.hmacSha256Hex(orderId + "|pay_MIX", GATEWAY_SECRET);
        String event = """
                {"event":"payment.captured","payload":{"payment":{"entity":{"id":"pay_MIX","order_id":"%s"}}}}"""
                .formatted(orderId);

        List<String> outcomes = race(i -> () -> i % 2 == 0 ? verify(orderId, "pay_MIX", signature) : "webhook " + webhook(event));

        assertThat(outcomes).doesNotContain("FAILED", "REFUNDED", "REFUND_PENDING");
        assertThat(outcomes).filteredOn(o -> o.equals("webhook processed")).hasSizeLessThanOrEqualTo(1);
        assertExactlyOneConfirmedBooking();
    }

    private void assertExactlyOneConfirmedBooking() {
        assertThat(data.count("select count(*) from bookings where status = 'CONFIRMED'")).isEqualTo(1);
        assertThat(data.count("select count(*) from booking_seats where seat_id = ?", seat)).isEqualTo(1);
        assertThat(data.count("select count(*) from seats where id = ? and status = 'SOLD'", seat)).isEqualTo(1);
        assertThat(data.count("select count(*) from payments where status = 'CAPTURED'")).isEqualTo(1);
        assertThat(data.count("select count(*) from tickets")).isEqualTo(1);
    }

    private String pendingBookingOrder() {
        String guest = newGuest();
        data.lock(show, guest, seat);
        String reference = data.checkout(show, guest, newKey(), seat).getBody().get("booking").get("reference").asText();
        return jdbc.queryForObject("select p.gateway_order_id from payments p join bookings b on b.id = p.booking_id "
                + "where b.booking_reference = ?", String.class, reference);
    }

    private String verify(String orderId, String paymentId, String signature) {
        return data.call(HttpMethod.POST, "/api/payments/verify", null, null,
                "{\"orderId\":\"" + orderId + "\",\"paymentId\":\"" + paymentId + "\",\"signature\":\"" + signature + "\"}")
                .getBody().get("outcome").asText();
    }

    private String webhook(String body) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("X-Razorpay-Signature", Signatures.hmacSha256Hex(body, GATEWAY_SECRET));
        headers.set("X-Razorpay-Event-Id", "evt_storm");
        return rest.exchange("/api/payments/webhook", HttpMethod.POST, new HttpEntity<>(body, headers), JsonNode.class)
                .getBody().get("status").asText();
    }

    /** Starts all requests on their own (virtual) threads, releases them at the same instant, and collects the outcomes. */
    private List<String> race(IntFunction<Callable<String>> request) throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        try (ExecutorService threads = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<String>> futures = new ArrayList<>();
            for (int i = 0; i < REQUESTS; i++) {
                Callable<String> call = request.apply(i);
                futures.add(threads.submit(() -> {
                    start.await();
                    return call.call();
                }));
            }
            long began = System.nanoTime();
            start.countDown();
            List<String> outcomes = new ArrayList<>();
            for (Future<String> future : futures) {
                outcomes.add(future.get());
            }
            log.info("{} parallel requests in {} ms -> {}", REQUESTS, (System.nanoTime() - began) / 1_000_000, count(outcomes));
            return outcomes;
        }
    }

    private static Map<String, Long> count(List<String> outcomes) {
        return outcomes.stream().collect(Collectors.groupingBy(o -> o, Collectors.counting()));
    }
}
