package com.devisri.seatlock;

import java.sql.Timestamp;
import java.time.Duration;
import java.util.Arrays;
import java.util.UUID;
import java.util.stream.Collectors;

import com.devisri.seatlock.booking.BookingController;
import com.devisri.seatlock.hold.HoldController;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Small helpers shared by the HTTP tests: fresh tables, a show with seats, and the checkout flow as a guest
 * (lock seats -> checkout with details -> pay with the simulated gateway).
 */
public final class TestData {

    private final JdbcTemplate jdbc;
    private final TestRestTemplate rest;

    public TestData(JdbcTemplate jdbc, TestRestTemplate rest) {
        this.jdbc = jdbc;
        this.rest = rest;
    }

    public void emptyTables() {
        jdbc.update("delete from tickets");
        jdbc.update("delete from payment_events");
        jdbc.update("delete from payments");
        jdbc.update("delete from booking_seats");
        jdbc.update("delete from bookings");
        jdbc.update("delete from seats");
        jdbc.update("delete from shows");
    }

    public long show(String title) {
        jdbc.update("insert into shows (title, venue, starts_at) values (?, 'Test Hall', ?)",
                title, Timestamp.from(FixedClock.NOW.plus(Duration.ofDays(3))));
        return jdbc.queryForObject("select max(id) from shows", Long.class);
    }

    public long seat(long showId, String row, int number, int pricePaise) {
        jdbc.update("insert into seats (show_id, row_label, seat_number, price_paise) values (?, ?, ?, ?)",
                showId, row, number, pricePaise);
        return jdbc.queryForObject("select max(id) from seats", Long.class);
    }

    public static String newGuest() {
        return UUID.randomUUID().toString();
    }

    public static String newKey() {
        return UUID.randomUUID().toString();
    }

    public ResponseEntity<JsonNode> hold(long showId, long seatId, String guest) {
        return call(HttpMethod.PUT, "/api/shows/" + showId + "/seats/" + seatId + "/hold", guest, null, null);
    }

    /** Lock a whole selection for checkout. */
    public ResponseEntity<JsonNode> lock(long showId, String guest, long... seatIds) {
        return call(HttpMethod.POST, "/api/shows/" + showId + "/locks", guest, null, "{\"seatIds\":" + ids(seatIds) + "}");
    }

    /** Checkout (PENDING booking + payment order) for seats the guest locked. */
    public ResponseEntity<JsonNode> checkout(long showId, String guest, String idempotencyKey, long... seatIds) {
        return call(HttpMethod.POST, "/api/bookings", guest, idempotencyKey, """
                {"showId":%d,"seatIds":%s,"name":"Devi Test","email":"devi@example.com","phone":"+91 98765 43210"}"""
                .formatted(showId, ids(seatIds)));
    }

    /** Pay for a booking with the simulated gateway (signed like a real Razorpay payment). */
    public ResponseEntity<JsonNode> pay(String guest, String bookingReference) {
        return call(HttpMethod.POST, "/api/payments/simulate", guest, null,
                "{\"bookingReference\":\"" + bookingReference + "\",\"outcome\":\"SUCCESS\"}");
    }

    /** The whole happy path: lock, checkout, pay. Returns the payment result. */
    public JsonNode book(long showId, String guest, long... seatIds) {
        lock(showId, guest, seatIds);
        String reference = checkout(showId, guest, newKey(), seatIds).getBody().get("booking").get("reference").asText();
        return pay(guest, reference).getBody();
    }

    public ResponseEntity<JsonNode> call(HttpMethod method, String url, String guest, String idempotencyKey, String json) {
        HttpHeaders headers = new HttpHeaders();
        if (guest != null) {
            headers.set(HoldController.GUEST_HEADER, guest);
        }
        if (idempotencyKey != null) {
            headers.set(BookingController.IDEMPOTENCY_HEADER, idempotencyKey);
        }
        if (json != null) {
            headers.setContentType(MediaType.APPLICATION_JSON);
        }
        return rest.exchange(url, method, new HttpEntity<>(json, headers), JsonNode.class);
    }

    public int count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Integer.class, args);
    }

    private static String ids(long... seatIds) {
        return Arrays.stream(seatIds).mapToObj(String::valueOf).collect(Collectors.joining(",", "[", "]"));
    }
}
