package com.devisri.seatlock.schema;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The rules the database itself enforces, whatever the Java code does.
 * Runs twice: on H2 ({@link H2SchemaTest}, works on any laptop) and on real Postgres ({@link PostgresSchemaTest}, CI).
 * Every test starts from empty tables with one show and two seats.
 */
abstract class SchemaRulesTest {

    @Autowired
    protected JdbcTemplate jdbc;

    @BeforeEach
    void oneShowWithTwoSeats() {
        // H2 does not always roll back a test after a constraint error, so start from empty tables.
        jdbc.update("delete from tickets");
        jdbc.update("delete from payment_events");
        jdbc.update("delete from payments");
        jdbc.update("delete from booking_seats");
        jdbc.update("delete from bookings");
        jdbc.update("delete from seats");
        jdbc.update("delete from shows");
        jdbc.update("insert into shows (id, title, venue, starts_at) values (1, 'Demo Show', 'Hall A', current_timestamp)");
        jdbc.update("insert into seats (id, show_id, row_label, seat_number, price_paise) values (10, 1, 'A', 1, 2500)");
        jdbc.update("insert into seats (id, show_id, row_label, seat_number, price_paise) values (11, 1, 'A', 2, 2500)");
    }

    @Test
    void newSeatsStartAvailableAtVersionZero() {
        assertThat(jdbc.queryForMap("select status, version from seats where id = 10"))
                .containsEntry("status", "AVAILABLE")
                .containsEntry("version", 0L);
    }

    @Test
    void aSeatCanBeSoldOnlyOnce() {
        booking(100, "key-1");
        booking(101, "key-2");
        jdbc.update("insert into booking_seats (booking_id, seat_id) values (100, 10)");

        assertThatThrownBy(() -> jdbc.update("insert into booking_seats (booking_id, seat_id) values (101, 10)"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void differentSeatsOfTheSameShowCanBothBeSold() {
        booking(100, "key-1");
        booking(101, "key-2");
        jdbc.update("insert into booking_seats (booking_id, seat_id) values (100, 10)");
        jdbc.update("insert into booking_seats (booking_id, seat_id) values (101, 11)");

        assertThat(jdbc.queryForObject("select count(*) from booking_seats", Integer.class)).isEqualTo(2);
    }

    @Test
    void anIdempotencyKeyCanBeUsedOnlyOnce() {
        booking(100, "same-key");

        assertThatThrownBy(() -> booking(101, "same-key")).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void aShowCannotHaveTheSameSeatTwice() {
        assertThatThrownBy(() -> jdbc.update(
                "insert into seats (id, show_id, row_label, seat_number, price_paise) values (12, 1, 'A', 1, 2500)"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void seatStatusMustBeKnown() {
        assertThatThrownBy(() -> jdbc.update("update seats set status = 'MAYBE' where id = 10"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void aBookingReferenceIsUnique() {
        booking(100, "key-1");

        // booking 100 already has reference SL-100
        assertThatThrownBy(() -> jdbc.update("insert into bookings (id, show_id, guest_id, idempotency_key, total_paise, "
                + "created_at, booking_reference, updated_at) "
                + "values (102, 1, 'g', 'key-9', 1, current_timestamp, 'SL-100', current_timestamp)"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void bookingStatusMustBeKnown() {
        booking(100, "key-1");

        assertThatThrownBy(() -> jdbc.update("update bookings set status = 'MAYBE' where id = 100"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void theSameGatewayPaymentCanBeRecordedOnlyOnce() {
        booking(100, "key-1");
        booking(101, "key-2");
        payment(100, "order_1", "pay_1");

        assertThatThrownBy(() -> payment(101, "order_2", "pay_1")).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void aBookingHasOnlyOnePaymentOrder() {
        booking(100, "key-1");
        payment(100, "order_1", null);

        assertThatThrownBy(() -> payment(100, "order_2", null)).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void aWebhookEventIsStoredOnlyOnce() {
        String insert = "insert into payment_events (event_id, event_type, received_at) values ('evt_1', 'payment.captured', current_timestamp)";
        jdbc.update(insert);

        assertThatThrownBy(() -> jdbc.update(insert)).isInstanceOf(DataIntegrityViolationException.class);
    }

    private void booking(long id, String idempotencyKey) {
        jdbc.update("insert into bookings (id, show_id, guest_id, idempotency_key, total_paise, created_at, "
                + "booking_reference, updated_at) values (?, 1, 'guest-1', ?, 2500, current_timestamp, ?, current_timestamp)",
                id, idempotencyKey, "SL-" + id);
    }

    private void payment(long bookingId, String orderId, String paymentId) {
        jdbc.update("insert into payments (booking_id, gateway, gateway_order_id, gateway_payment_id, amount_paise, "
                + "currency, status, created_at, updated_at) values (?, 'SIMULATED', ?, ?, 2500, 'INR', 'CREATED', "
                + "current_timestamp, current_timestamp)", bookingId, orderId, paymentId);
    }
}
