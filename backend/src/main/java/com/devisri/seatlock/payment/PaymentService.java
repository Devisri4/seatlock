package com.devisri.seatlock.payment;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.EnumSet;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

import com.devisri.seatlock.booking.Booking;
import com.devisri.seatlock.booking.BookingDtos.PaymentView;
import com.devisri.seatlock.booking.BookingLifecycle;
import com.devisri.seatlock.booking.BookingRepository;
import com.devisri.seatlock.booking.BookingStatus;
import com.devisri.seatlock.booking.BookingViews;
import com.devisri.seatlock.booking.BookingViews.BookingView;
import com.devisri.seatlock.ticket.TicketService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.ErrorResponseException;

/**
 * Payments, with one rule above all: a booking is confirmed only by a payment whose signature the SERVER checked,
 * and each payment is applied exactly once. Browser callback, simulated payment and Razorpay webhook all end in
 * {@link #capture}, whose first statement is a conditional update that only one request can win.
 */
@Service
public class PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

    public enum Outcome { CONFIRMED, ALREADY_CONFIRMED, FAILED, REFUND_PENDING, REFUNDED }

    /** What the payment page shows after a payment attempt. */
    public record PaymentResult(Outcome outcome, String message, BookingView booking) {
    }

    record PaymentRow(long id, long bookingId, String gateway, String orderId, String paymentId, int amountPaise,
                      String currency, String status) {
    }

    private enum Step { CONFIRMED, DUPLICATE, LATE }

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transaction;
    private final PaymentGateway gateway;
    private final PaymentProperties properties;
    private final BookingRepository bookings;
    private final BookingViews views;
    private final BookingLifecycle lifecycle;
    private final TicketService tickets;
    private final ObjectMapper json;
    private final Clock clock;

    public PaymentService(JdbcTemplate jdbc, TransactionTemplate transaction, PaymentGateway gateway,
                          PaymentProperties properties, BookingRepository bookings, BookingViews views,
                          BookingLifecycle lifecycle, TicketService tickets, ObjectMapper json, Clock clock) {
        this.jdbc = jdbc;
        this.transaction = transaction;
        this.gateway = gateway;
        this.properties = properties;
        this.bookings = bookings;
        this.views = views;
        this.lifecycle = lifecycle;
        this.tickets = tickets;
        this.json = json;
        this.clock = clock;
    }

    /** The booking's payment order, created at the gateway the first time it's needed (one per booking). */
    public PaymentView ensureOrder(Booking booking) {
        PaymentRow row = byBooking(booking.getId());
        if (row == null) {
            String orderId = gateway.createOrder(booking.getReference(), booking.getTotalPaise(), properties.currency());
            Timestamp now = Timestamp.from(clock.instant());
            try {
                jdbc.update("""
                        insert into payments (booking_id, gateway, gateway_order_id, amount_paise, currency, status,
                                              created_at, updated_at) values (?, ?, ?, ?, ?, 'CREATED', ?, ?)""",
                        booking.getId(), gateway.name(), orderId, booking.getTotalPaise(), properties.currency(), now, now);
            } catch (DataIntegrityViolationException alreadyThere) {
                // A retry of the same checkout created the order a moment earlier; use that one.
            }
            row = byBooking(booking.getId());
        }
        return new PaymentView(row.gateway(), row.orderId(), row.amountPaise(), row.currency(), gateway.publicKeyId());
    }

    /** The browser's report from Razorpay Checkout. Trusted only if the signature is right. */
    public PaymentResult verify(String orderId, String paymentId, String signature) {
        if (!gateway.isValidPaymentSignature(orderId, paymentId, signature)) {
            throw new ErrorResponseException(HttpStatus.BAD_REQUEST, ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST,
                    "The payment could not be verified. You have not been charged twice; please contact support if money left your account."), null);
        }
        return capture(orderId, paymentId);
    }

    /**
     * The demo's "Pay" button when Razorpay isn't configured: signs a fake payment exactly as Razorpay would and runs
     * it through the same verification. Only the guest who made the booking can pay for it.
     */
    public PaymentResult simulate(String bookingReference, UUID guestId, boolean succeed) {
        if (!(gateway instanceof SimulatedGateway simulated)) {
            throw new ErrorResponseException(HttpStatus.NOT_FOUND, ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND,
                    "Simulated payments are switched off because Razorpay is configured"), null);
        }
        Booking booking = bookings.findByReference(bookingReference)
                .filter(b -> b.getGuestId().equals(guestId.toString()))
                .orElseThrow(() -> new ErrorResponseException(HttpStatus.NOT_FOUND,
                        ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, "Booking not found"), null));
        String orderId = ensureOrder(booking).orderId();
        if (!succeed) {
            markFailed(orderId, "Card declined (simulated)");
            return new PaymentResult(Outcome.FAILED, "The payment was declined. Your seats are still held, so you can try again.",
                    views.of(reload(booking.getId())));
        }
        SimulatedGateway.SignedPayment payment = simulated.pay(orderId);
        return verify(payment.orderId(), payment.paymentId(), payment.signature());
    }

    /**
     * A Razorpay webhook. The signature covers the raw body, so it's checked before anything is parsed; each event id
     * is processed once (Razorpay retries and may deliver twice). Returns processed / duplicate / ignored.
     */
    public String webhook(String rawBody, String signature, String eventIdHeader) {
        if (!gateway.isValidWebhookSignature(rawBody, signature)) {
            throw new ErrorResponseException(HttpStatus.BAD_REQUEST,
                    ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Invalid webhook signature"), null);
        }
        JsonNode event;
        try {
            event = json.readTree(rawBody);
        } catch (JsonProcessingException e) {
            throw new ErrorResponseException(HttpStatus.BAD_REQUEST,
                    ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Webhook body is not JSON"), null);
        }
        String type = event.path("event").asText("");
        String eventId = eventIdHeader != null && !eventIdHeader.isBlank() ? eventIdHeader.strip() : "body-" + sha256(rawBody);
        try {
            jdbc.update("insert into payment_events (event_id, event_type, received_at) values (?, ?, ?)",
                    eventId, type.isEmpty() ? "unknown" : type, Timestamp.from(clock.instant()));
        } catch (DataIntegrityViolationException seenBefore) {
            return "duplicate";
        }
        try {
            JsonNode payment = event.at("/payload/payment/entity");
            String orderId = payment.path("order_id").asText("");
            if (orderId.isEmpty() || byOrder(orderId) == null) {
                return "ignored"; // not one of our orders (e.g. a test event from the dashboard)
            }
            switch (type) {
                case "payment.captured", "order.paid" -> capture(orderId, payment.path("id").asText());
                case "payment.failed" -> markFailed(orderId, payment.path("error_description").asText("Payment failed"));
                default -> {
                    return "ignored";
                }
            }
            return "processed";
        } catch (RuntimeException e) {
            // Not processed: forget the event id so Razorpay's retry is handled instead of skipped.
            jdbc.update("delete from payment_events where event_id = ?", eventId);
            throw e;
        }
    }

    /**
     * Applies a verified payment exactly once.
     * <ol>
     *   <li>Claim the payment: CREATED/FAILED -> CAPTURED. Only one concurrent request can change that row.</li>
     *   <li>If the booking is still PENDING and in time: CONFIRMED, its seats SOLD, a ticket issued, one transaction.</li>
     *   <li>Otherwise the money came too late (seats already released): refund it, never hand out sold seats.</li>
     * </ol>
     */
    PaymentResult capture(String orderId, String paymentId) {
        PaymentRow payment = byOrder(orderId);
        if (payment == null) {
            throw new ErrorResponseException(HttpStatus.NOT_FOUND,
                    ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, "Unknown payment order"), null);
        }
        Instant now = clock.instant();
        Step step;
        try {
            step = transaction.execute(tx -> {
                int claimed = jdbc.update("""
                        update payments set status = 'CAPTURED', gateway_payment_id = ?, failure_reason = null, updated_at = ?
                        where id = ? and status in ('CREATED', 'FAILED')""", paymentId, Timestamp.from(now), payment.id());
                if (claimed == 0) {
                    return Step.DUPLICATE;
                }
                int confirmed = jdbc.update("""
                        update bookings set status = 'CONFIRMED', updated_at = ?
                        where id = ? and status = 'PENDING' and expires_at > ?""",
                        Timestamp.from(now), payment.bookingId(), Timestamp.from(now));
                if (confirmed == 1) {
                    sellSeats(payment.bookingId());
                    tickets.createFor(payment.bookingId(), now);
                    return Step.CONFIRMED;
                }
                jdbc.update("update payments set status = 'REFUND_PENDING', updated_at = ? where id = ?",
                        Timestamp.from(now), payment.id());
                lifecycle.close(payment.bookingId(), BookingStatus.REFUND_PENDING, EnumSet.of(BookingStatus.PENDING,
                        BookingStatus.EXPIRED, BookingStatus.CANCELLED, BookingStatus.FAILED));
                return Step.LATE;
            });
        } catch (DataIntegrityViolationException samePaymentElsewhere) {
            step = Step.DUPLICATE;
        }

        Booking booking = reload(payment.bookingId());
        return switch (step) {
            case CONFIRMED -> {
                lifecycle.afterConfirmed(booking);
                log.info("Booking {} confirmed by payment {}", booking.getReference(), paymentId);
                yield new PaymentResult(Outcome.CONFIRMED, "Payment received. Enjoy the show!", views.of(booking));
            }
            case LATE -> {
                lifecycle.afterClosed(booking);
                log.warn("Payment {} arrived after booking {} expired; refunding", paymentId, booking.getReference());
                boolean refunded = refund(byOrder(orderId));
                Booking now2 = reload(booking.getId());
                yield new PaymentResult(refunded ? Outcome.REFUNDED : Outcome.REFUND_PENDING,
                        "Your payment arrived after the 5-minute hold ran out, so the seats were released. "
                                + "The full amount is being refunded.", views.of(now2));
            }
            case DUPLICATE -> duplicate(payment, orderId, paymentId, booking);
        };
    }

    /** A payment we've already applied: answer the same as the first time (idempotent). */
    private PaymentResult duplicate(PaymentRow before, String orderId, String paymentId, Booking booking) {
        PaymentRow current = byOrder(orderId);
        if (current.paymentId() != null && !current.paymentId().equals(paymentId)) {
            // A second, different successful payment for the same order (e.g. paid in two tabs): give it back.
            log.warn("Second payment {} for order {} (already paid by {}); refunding it", paymentId, orderId, current.paymentId());
            try {
                gateway.refund(paymentId, before.amountPaise());
            } catch (RuntimeException e) {
                log.error("Refund of duplicate payment {} failed; refund it manually", paymentId);
            }
        }
        return switch (booking.getStatus()) {
            case CONFIRMED -> new PaymentResult(Outcome.ALREADY_CONFIRMED, "This payment was already received.", views.of(booking));
            case REFUNDED -> new PaymentResult(Outcome.REFUNDED, "This payment has been refunded.", views.of(booking));
            case REFUND_PENDING -> new PaymentResult(Outcome.REFUND_PENDING, "This payment is being refunded.", views.of(booking));
            default -> new PaymentResult(Outcome.FAILED, "This payment could not be applied to the booking.", views.of(booking));
        };
    }

    /**
     * All seats of the booking go AVAILABLE -> SOLD (version + 1). If even one wasn't available, the whole confirmation
     * rolls back. It can't happen while booking_seats guarantees one active booking per seat; this is the last check.
     */
    private void sellSeats(long bookingId) {
        int owned = jdbc.queryForObject("select count(*) from booking_seats where booking_id = ?", Integer.class, bookingId);
        int sold = jdbc.update("""
                update seats set status = 'SOLD', version = version + 1
                where status = 'AVAILABLE' and id in (select seat_id from booking_seats where booking_id = ?)""", bookingId);
        if (owned == 0 || sold != owned) {
            throw new IllegalStateException("Booking " + bookingId + " owns " + owned + " seats but " + sold + " could be sold");
        }
    }

    /** A failed attempt (card declined...): the booking stays PENDING, so the guest can try again until it expires. */
    void markFailed(String orderId, String reason) {
        jdbc.update("""
                update payments set status = 'FAILED', failure_reason = ?, updated_at = ?
                where gateway_order_id = ? and status in ('CREATED', 'FAILED')""",
                reason.length() > 300 ? reason.substring(0, 300) : reason, Timestamp.from(clock.instant()), orderId);
    }

    /** Refunds a REFUND_PENDING payment. Returns true when done; on failure it stays pending for the retry job. */
    boolean refund(PaymentRow row) {
        if (row == null || row.paymentId() == null || !"REFUND_PENDING".equals(row.status())) {
            return false;
        }
        try {
            String refundId = gateway.refund(row.paymentId(), row.amountPaise());
            Timestamp now = Timestamp.from(clock.instant());
            transaction.executeWithoutResult(tx -> {
                jdbc.update("update payments set status = 'REFUNDED', refund_id = ?, updated_at = ? where id = ? and status = 'REFUND_PENDING'",
                        refundId, now, row.id());
                jdbc.update("update bookings set status = 'REFUNDED', updated_at = ? where id = ? and status = 'REFUND_PENDING'",
                        now, row.bookingId());
            });
            return true;
        } catch (RuntimeException e) {
            log.warn("Refund of payment {} failed, will retry: {}", row.paymentId(), e.getMessage());
            return false;
        }
    }

    /** Every minute: retry refunds that failed (e.g. the gateway was down). */
    @Scheduled(fixedDelayString = "${seatlock.payments.refund-retry-interval:60s}", initialDelayString = "30s")
    public void retryRefunds() {
        Timestamp quietSince = Timestamp.from(clock.instant().minus(Duration.ofMinutes(1)));
        List<PaymentRow> pending = jdbc.query(SELECT + " where status = 'REFUND_PENDING' and updated_at < ?", this::row, quietSince);
        pending.forEach(this::refund);
    }

    private static final String SELECT = "select id, booking_id, gateway, gateway_order_id, gateway_payment_id, "
            + "amount_paise, currency, status from payments";

    private PaymentRow byOrder(String orderId) {
        return jdbc.query(SELECT + " where gateway_order_id = ?", this::row, orderId).stream().findFirst().orElse(null);
    }

    private PaymentRow byBooking(long bookingId) {
        return jdbc.query(SELECT + " where booking_id = ?", this::row, bookingId).stream().findFirst().orElse(null);
    }

    private PaymentRow row(java.sql.ResultSet rs, int i) throws java.sql.SQLException {
        return new PaymentRow(rs.getLong(1), rs.getLong(2), rs.getString(3), rs.getString(4), rs.getString(5),
                rs.getInt(6), rs.getString(7), rs.getString(8));
    }

    private Booking reload(long bookingId) {
        return bookings.findById(bookingId).orElseThrow();
    }

    private static String sha256(String text) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
