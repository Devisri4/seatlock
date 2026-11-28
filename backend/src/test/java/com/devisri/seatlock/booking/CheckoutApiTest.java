package com.devisri.seatlock.booking;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import com.devisri.seatlock.FixedClock;
import com.devisri.seatlock.TestData;
import com.devisri.seatlock.payment.Signatures;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import static com.devisri.seatlock.FixedClock.NOW;
import static com.devisri.seatlock.TestData.newGuest;
import static com.devisri.seatlock.TestData.newKey;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Guest checkout over HTTP: lock seats, give details, pay (simulated gateway, real signature checks), get a ticket.
 * H2 + in-memory holds; "now" is fixed at 2030-01-01T00:00Z, so a fresh lock ends at 00:05.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = "seatlock.demo-data.enabled=false")
@Import(FixedClock.class)
class CheckoutApiTest {

    static final String GATEWAY_SECRET = "seatlock-simulated-gateway";

    @Autowired
    private TestRestTemplate rest;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private BookingRepository bookings;

    @Autowired
    private BookingLifecycle lifecycle;

    @Autowired
    private TransactionTemplate transaction;

    private TestData data;
    private long show;
    private long a1;
    private long a2;
    private long a3;
    private final String alice = newGuest();
    private final String bob = newGuest();

    @BeforeEach
    void setUp() {
        data = new TestData(jdbc, rest);
        data.emptyTables();
        show = data.show("Neon Monsoon");
        a1 = data.seat(show, "A", 1, 25_000);
        a2 = data.seat(show, "A", 2, 18_000);
        a3 = data.seat(show, "A", 3, 18_000);
    }

    @Nested
    class Locking {

        @Test
        void aWholeSelectionIsLockedAtOnceForFiveMinutes() {
            ResponseEntity<JsonNode> lock = data.lock(show, alice, a2, a1);

            assertThat(lock.getStatusCode()).isEqualTo(HttpStatus.OK);
            assertThat(lock.getBody().get("seatIds")).extracting(JsonNode::asLong).containsExactly(a1, a2);
            assertThat(Instant.parse(lock.getBody().get("expiresAt").asText())).isEqualTo(NOW.plus(Duration.ofMinutes(5)));
            assertThat(seat(alice, 0).get("heldByYou").asBoolean()).isTrue();
            assertThat(seat(alice, 1).get("heldByYou").asBoolean()).isTrue();
        }

        @Test
        void ifOneSeatIsTakenNoSeatIsLocked() {
            data.lock(show, bob, a2);

            ResponseEntity<JsonNode> lock = data.lock(show, alice, a1, a2);

            assertThat(lock.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
            assertThat(lock.getBody().get("detail").asText()).isEqualTo("Seat A2 was just taken by someone else");
            assertThat(seat(alice, 0).get("status").asText()).as("A1 was not half-locked").isEqualTo("AVAILABLE");
        }

        @Test
        void lockingANewSelectionLetsGoOfTheOldOne() {
            data.lock(show, alice, a1);

            data.lock(show, alice, a2);

            assertThat(seat(bob, 0).get("status").asText()).isEqualTo("AVAILABLE");
            assertThat(seat(alice, 1).get("heldByYou").asBoolean()).isTrue();
        }

        @Test
        void leavingCheckoutReleasesEverySeat() {
            data.lock(show, alice, a1, a2);

            assertThat(data.call(HttpMethod.DELETE, "/api/shows/" + show + "/locks", alice, null, null).getStatusCode())
                    .isEqualTo(HttpStatus.NO_CONTENT);

            assertThat(seat(bob, 0).get("status").asText()).isEqualTo("AVAILABLE");
            assertThat(seat(bob, 1).get("status").asText()).isEqualTo("AVAILABLE");
        }

        @Test
        void aSelectionMustHaveOneToTenSeats() {
            assertThat(data.lock(show, alice).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
            assertThat(data.lock(show, alice, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        }
    }

    @Nested
    class Checkout {

        @Test
        void createsAPendingBookingWithAnUnguessableReferenceAndAPaymentOrder() {
            data.lock(show, alice, a1, a2);

            ResponseEntity<JsonNode> response = data.checkout(show, alice, newKey(), a1, a2);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
            JsonNode booking = response.getBody().get("booking");
            assertThat(booking.get("reference").asText()).matches("SL-[2-9A-HJKMNP-TV-Z]{8}");
            assertThat(booking.get("status").asText()).isEqualTo("PENDING");
            assertThat(booking.get("seats")).extracting(JsonNode::asText).containsExactly("A1", "A2");
            assertThat(booking.get("totalPaise").asInt()).isEqualTo(43_000);
            assertThat(Instant.parse(booking.get("expiresAt").asText())).as("ends with the lock")
                    .isEqualTo(NOW.plus(Duration.ofMinutes(5)));
            assertThat(booking.get("customerEmail").asText()).isEqualTo("devi@example.com");
            JsonNode payment = response.getBody().get("payment");
            assertThat(payment.get("gateway").asText()).isEqualTo("SIMULATED");
            assertThat(payment.get("orderId").asText()).startsWith("order_SIM");
            assertThat(payment.get("amountPaise").asInt()).isEqualTo(43_000);
            assertThat(payment.get("currency").asText()).isEqualTo("INR");
        }

        @Test
        void seatsMustBeLockedByTheGuestFirst() {
            ResponseEntity<JsonNode> response = data.checkout(show, alice, newKey(), a1);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
            assertThat(response.getBody().get("detail").asText()).startsWith("Seat A1 is not locked for you");
        }

        @Test
        void retryingWithTheSameKeyReturnsTheSameBookingAndOrder() {
            data.lock(show, alice, a1);
            String key = newKey();

            ResponseEntity<JsonNode> first = data.checkout(show, alice, key, a1);
            ResponseEntity<JsonNode> again = data.checkout(show, alice, key, a1);

            assertThat(first.getStatusCode()).isEqualTo(HttpStatus.CREATED);
            assertThat(again.getStatusCode()).isEqualTo(HttpStatus.OK);
            assertThat(reference(again)).isEqualTo(reference(first));
            assertThat(again.getBody().get("payment").get("orderId")).isEqualTo(first.getBody().get("payment").get("orderId"));
            assertThat(data.count("select count(*) from bookings")).isEqualTo(1);
            assertThat(data.count("select count(*) from payments")).isEqualTo(1);
        }

        @Test
        void theSameKeyForOtherSeatsIsA422() {
            data.lock(show, alice, a1, a2);
            String key = newKey();
            data.checkout(show, alice, key, a1);

            assertThat(data.checkout(show, alice, key, a2).getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
        }

        @Test
        void customerDetailsAreValidated() {
            data.lock(show, alice, a1);
            String url = "/api/bookings";
            String valid = "\"showId\":" + show + ",\"seatIds\":[" + a1 + "]";

            assertThat(post(url, "{" + valid + ",\"name\":\"Devi\",\"email\":\"not-an-email\",\"phone\":\"9876543210\"}"))
                    .as("bad email").isEqualTo(HttpStatus.BAD_REQUEST);
            assertThat(post(url, "{" + valid + ",\"name\":\"Devi\",\"email\":\"d@example.com\",\"phone\":\"12\"}"))
                    .as("bad phone").isEqualTo(HttpStatus.BAD_REQUEST);
            assertThat(post(url, "{" + valid + ",\"name\":\"<script>\",\"email\":\"d@example.com\",\"phone\":\"9876543210\"}"))
                    .as("name with markup").isEqualTo(HttpStatus.BAD_REQUEST);
            assertThat(data.count("select count(*) from bookings")).isZero();
        }

        private HttpStatus post(String url, String json) {
            return (HttpStatus) data.call(HttpMethod.POST, url, alice, newKey(), json).getStatusCode();
        }
    }

    @Nested
    class Paying {

        @Test
        void aVerifiedPaymentConfirmsTheBookingSellsTheSeatsAndIssuesATicket() {
            JsonNode result = data.book(show, alice, a1, a2);

            assertThat(result.get("outcome").asText()).isEqualTo("CONFIRMED");
            JsonNode booking = result.get("booking");
            assertThat(booking.get("status").asText()).isEqualTo("CONFIRMED");
            assertThat(booking.get("ticketReference").asText()).matches("TKT-[2-9A-Z]{4}-[2-9A-Z]{4}-[2-9A-Z]{4}");
            assertThat(seat(bob, 0).get("status").asText()).isEqualTo("SOLD");
            assertThat(data.count("select count(*) from payments where status = 'CAPTURED'")).isEqualTo(1);
            assertThat(data.count("select count(*) from tickets")).isEqualTo(1);
        }

        @Test
        void paymentsArePostedToTheVerifyEndpointWithRazorpaysSignature() {
            String reference = checkout(a1);
            String orderId = orderOf(reference);
            String paymentId = "pay_TEST123";

            JsonNode result = verify(orderId, paymentId, Signatures.hmacSha256Hex(orderId + "|" + paymentId, GATEWAY_SECRET));

            assertThat(result.get("outcome").asText()).isEqualTo("CONFIRMED");
            assertThat(jdbc.queryForObject("select gateway_payment_id from payments", String.class)).isEqualTo(paymentId);
        }

        @Test
        void aForgedSignatureIsRejectedAndNothingChanges() {
            String reference = checkout(a1);

            ResponseEntity<JsonNode> response = data.call(HttpMethod.POST, "/api/payments/verify", null, null,
                    "{\"orderId\":\"" + orderOf(reference) + "\",\"paymentId\":\"pay_X\",\"signature\":\"deadbeef\"}");

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
            assertThat(status(reference)).isEqualTo("PENDING");
        }

        @Test
        void reportingTheSamePaymentAgainChangesNothing() {
            String reference = checkout(a1);
            String orderId = orderOf(reference);
            String signature = Signatures.hmacSha256Hex(orderId + "|pay_1", GATEWAY_SECRET);
            verify(orderId, "pay_1", signature);

            JsonNode again = verify(orderId, "pay_1", signature);

            assertThat(again.get("outcome").asText()).isEqualTo("ALREADY_CONFIRMED");
            assertThat(data.count("select count(*) from tickets")).isEqualTo(1);
        }

        @Test
        void aDeclinedPaymentKeepsTheSeatsSoTheGuestCanTryAgain() {
            String reference = checkout(a1);

            JsonNode declined = data.call(HttpMethod.POST, "/api/payments/simulate", alice, null,
                    "{\"bookingReference\":\"" + reference + "\",\"outcome\":\"FAILURE\"}").getBody();

            assertThat(declined.get("outcome").asText()).isEqualTo("FAILED");
            assertThat(status(reference)).isEqualTo("PENDING");
            assertThat(data.pay(alice, reference).getBody().get("outcome").asText()).isEqualTo("CONFIRMED");
        }

        @Test
        void aPaymentAfterTheBookingExpiredIsRefundedAndTheSeatIsNotSold() {
            String reference = checkout(a1);
            expiryJobAt(NOW.plus(Duration.ofMinutes(6))).expireOverdue();
            assertThat(status(reference)).isEqualTo("EXPIRED");

            JsonNode late = data.pay(alice, reference).getBody();

            assertThat(late.get("outcome").asText()).isEqualTo("REFUNDED");
            assertThat(late.get("message").asText()).contains("refunded");
            assertThat(status(reference)).isEqualTo("REFUNDED");
            assertThat(jdbc.queryForObject("select status from payments", String.class)).isEqualTo("REFUNDED");
            assertThat(seat(bob, 0).get("status").asText()).isEqualTo("AVAILABLE");
            assertThat(data.count("select count(*) from tickets")).isZero();
        }

        @Test
        void onlyTheGuestWhoBookedCanUseTheDemoPayment() {
            String reference = checkout(a1);

            assertThat(data.pay(bob, reference).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        }
    }

    @Nested
    class Webhooks {

        @Test
        void aSignedPaymentCapturedEventConfirmsTheBooking() {
            String reference = checkout(a1);

            assertThat(webhook(capturedEvent(orderOf(reference), "pay_WH1"), "evt_1", true).get("status").asText())
                    .isEqualTo("processed");

            assertThat(status(reference)).isEqualTo("CONFIRMED");
        }

        @Test
        void theSameEventDeliveredTwiceIsProcessedOnce() {
            String reference = checkout(a1);
            String event = capturedEvent(orderOf(reference), "pay_WH1");
            webhook(event, "evt_1", true);

            assertThat(webhook(event, "evt_1", true).get("status").asText()).isEqualTo("duplicate");
            assertThat(data.count("select count(*) from tickets")).isEqualTo(1);
        }

        @Test
        void theWebhookAndTheBrowserReportingTheSamePaymentConfirmOnce() {
            String reference = checkout(a1);
            String orderId = orderOf(reference);
            webhook(capturedEvent(orderId, "pay_1"), "evt_1", true);

            JsonNode browser = verify(orderId, "pay_1", Signatures.hmacSha256Hex(orderId + "|pay_1", GATEWAY_SECRET));

            assertThat(browser.get("outcome").asText()).isEqualTo("ALREADY_CONFIRMED");
            assertThat(data.count("select count(*) from tickets")).isEqualTo(1);
        }

        @Test
        void aWebhookWithAWrongSignatureIsRejected() {
            String reference = checkout(a1);

            ResponseEntity<JsonNode> response = rawWebhook(capturedEvent(orderOf(reference), "pay_1"), "evt_1", "0000");

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
            assertThat(status(reference)).isEqualTo("PENDING");
        }

        @Test
        void eventsForOrdersWeDontKnowAreIgnored() {
            assertThat(webhook(capturedEvent("order_SOMEONE_ELSE", "pay_1"), "evt_9", true).get("status").asText())
                    .isEqualTo("ignored");
        }

        @Test
        void aPaymentFailedEventKeepsTheBookingPending() {
            String reference = checkout(a1);
            String failed = """
                    {"event":"payment.failed","payload":{"payment":{"entity":
                    {"id":"pay_F","order_id":"%s","status":"failed","error_description":"Card declined"}}}}"""
                    .formatted(orderOf(reference));

            webhook(failed, "evt_f", true);

            assertThat(status(reference)).isEqualTo("PENDING");
            assertThat(jdbc.queryForObject("select failure_reason from payments", String.class)).isEqualTo("Card declined");
        }

        private String capturedEvent(String orderId, String paymentId) {
            return """
                    {"event":"payment.captured","payload":{"payment":{"entity":
                    {"id":"%s","order_id":"%s","status":"captured","amount":25000}}}}""".formatted(paymentId, orderId);
        }

        private JsonNode webhook(String body, String eventId, boolean signed) {
            return rawWebhook(body, eventId, signed ? Signatures.hmacSha256Hex(body, GATEWAY_SECRET) : "x").getBody();
        }

        private ResponseEntity<JsonNode> rawWebhook(String body, String eventId, String signature) {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.set("X-Razorpay-Signature", signature);
            headers.set("X-Razorpay-Event-Id", eventId);
            return rest.exchange("/api/payments/webhook", HttpMethod.POST, new HttpEntity<>(body, headers), JsonNode.class);
        }
    }

    @Nested
    class Lifecycle {

        @Test
        void unpaidBookingsExpireAndTheirSeatsAreFreeAgain() {
            String reference = checkout(a1);

            assertThat(expiryJobAt(NOW.plus(Duration.ofMinutes(4))).expireOverdue()).as("not yet").isZero();
            assertThat(expiryJobAt(NOW.plus(Duration.ofMinutes(6))).expireOverdue()).isEqualTo(1);
            assertThat(expiryJobAt(NOW.plus(Duration.ofMinutes(7))).expireOverdue()).as("running again changes nothing").isZero();

            assertThat(status(reference)).isEqualTo("EXPIRED");
            assertThat(data.count("select count(*) from booking_seats")).isZero();
            assertThat(data.lock(show, bob, a1).getStatusCode()).isEqualTo(HttpStatus.OK);
        }

        @Test
        void aGuestCanCancelWhileWaitingForPayment() {
            String reference = checkout(a1);

            ResponseEntity<JsonNode> cancel = data.call(HttpMethod.DELETE, "/api/bookings/" + reference, alice, null, null);

            assertThat(cancel.getBody().get("status").asText()).isEqualTo("CANCELLED");
            assertThat(seat(bob, 0).get("status").asText()).isEqualTo("AVAILABLE");
            assertThat(data.call(HttpMethod.DELETE, "/api/bookings/" + reference, alice, null, null).getStatusCode())
                    .as("only once").isEqualTo(HttpStatus.CONFLICT);
        }

        @Test
        void nobodyElseCanCancelYourBooking() {
            String reference = checkout(a1);

            assertThat(data.call(HttpMethod.DELETE, "/api/bookings/" + reference, bob, null, null).getStatusCode())
                    .isEqualTo(HttpStatus.NOT_FOUND);
        }
    }

    @Nested
    class FindingBookingsAndTickets {

        @Test
        void aBookingIsFoundByItsGuestOrByReferencePlusEmail() {
            String reference = data.book(show, alice, a1).get("booking").get("reference").asText();

            assertThat(data.call(HttpMethod.GET, "/api/bookings/" + reference, alice, null, null).getStatusCode())
                    .as("the guest who booked").isEqualTo(HttpStatus.OK);
            assertThat(data.call(HttpMethod.GET, "/api/bookings/" + reference.toLowerCase() + "?email=DEVI@example.com",
                    null, null, null).getStatusCode()).as("reference + email, any case").isEqualTo(HttpStatus.OK);
        }

        @Test
        void aWrongEmailOrAnotherGuestGetsTheSame404() {
            String reference = data.book(show, alice, a1).get("booking").get("reference").asText();

            ResponseEntity<JsonNode> wrongEmail = data.call(HttpMethod.GET, "/api/bookings/" + reference + "?email=x@example.com",
                    null, null, null);
            ResponseEntity<JsonNode> otherGuest = data.call(HttpMethod.GET, "/api/bookings/" + reference, bob, null, null);
            ResponseEntity<JsonNode> noSuchBooking = data.call(HttpMethod.GET, "/api/bookings/SL-AAAAAAAA?email=devi@example.com",
                    null, null, null);

            assertThat(wrongEmail.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
            assertThat(otherGuest.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
            assertThat(noSuchBooking.getBody().get("detail")).isEqualTo(wrongEmail.getBody().get("detail"));
        }

        @Test
        void myBookingsListsThisGuestsBookingsNewestFirst() {
            data.book(show, alice, a1);
            data.book(show, bob, a2);

            JsonNode mine = data.call(HttpMethod.GET, "/api/bookings/mine", alice, null, null).getBody();

            assertThat(mine).hasSize(1);
            assertThat(mine.get(0).get("seats").get(0).asText()).isEqualTo("A1");
        }

        @Test
        void aTicketShowsTheEssentialsButNoContactDetails() {
            String ticketRef = data.book(show, alice, a1, a2).get("booking").get("ticketReference").asText();

            JsonNode ticket = rest.getForObject("/api/tickets/" + ticketRef, JsonNode.class);

            assertThat(ticket.get("showTitle").asText()).isEqualTo("Neon Monsoon");
            assertThat(ticket.get("seats")).extracting(JsonNode::asText).containsExactly("A1", "A2");
            assertThat(ticket.get("holderName").asText()).isEqualTo("Devi");
            assertThat(ticket.has("customerEmail")).isFalse();
            assertThat(ticket.has("customerPhone")).isFalse();
        }

        @Test
        void theTicketQrCodeIsAnSvgImage() {
            String ticketRef = data.book(show, alice, a1).get("booking").get("ticketReference").asText();

            ResponseEntity<String> qr = rest.getForEntity("/api/tickets/" + ticketRef + "/qr.svg", String.class);

            assertThat(qr.getStatusCode()).isEqualTo(HttpStatus.OK);
            assertThat(qr.getHeaders().getContentType().toString()).startsWith("image/svg+xml");
            assertThat(qr.getBody()).startsWith("<svg").contains("<path d=\"M");
            assertThat(rest.getForEntity("/api/tickets/TKT-NOPE-NOPE-NOPE/qr.svg", String.class).getStatusCode())
                    .isEqualTo(HttpStatus.NOT_FOUND);
        }
    }

    private String checkout(long... seatIds) {
        data.lock(show, alice, seatIds);
        return reference(data.checkout(show, alice, newKey(), seatIds));
    }

    private static String reference(ResponseEntity<JsonNode> checkout) {
        return checkout.getBody().get("booking").get("reference").asText();
    }

    private String orderOf(String reference) {
        return jdbc.queryForObject("select p.gateway_order_id from payments p join bookings b on b.id = p.booking_id "
                + "where b.booking_reference = ?", String.class, reference);
    }

    private String status(String reference) {
        return jdbc.queryForObject("select status from bookings where booking_reference = ?", String.class, reference);
    }

    private JsonNode verify(String orderId, String paymentId, String signature) {
        return data.call(HttpMethod.POST, "/api/payments/verify", null, null,
                "{\"orderId\":\"" + orderId + "\",\"paymentId\":\"" + paymentId + "\",\"signature\":\"" + signature + "\"}")
                .getBody();
    }

    private JsonNode seat(String guest, int index) {
        return data.call(HttpMethod.GET, "/api/shows/" + show, guest, null, null).getBody()
                .get("rows").get(0).get("seats").get(index);
    }

    private BookingExpiryJob expiryJobAt(Instant now) {
        return new BookingExpiryJob(jdbc, bookings, lifecycle, transaction, Clock.fixed(now, ZoneOffset.UTC));
    }
}
