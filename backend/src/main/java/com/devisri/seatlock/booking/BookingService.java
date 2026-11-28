package com.devisri.seatlock.booking;

import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.devisri.seatlock.booking.Booking.Customer;
import com.devisri.seatlock.booking.BookingDtos.CheckoutView;
import com.devisri.seatlock.booking.BookingDtos.CreateBookingRequest;
import com.devisri.seatlock.booking.BookingViews.BookingView;
import com.devisri.seatlock.hold.Hold;
import com.devisri.seatlock.hold.SeatHoldStore;
import com.devisri.seatlock.hold.SeatNotFoundException;
import com.devisri.seatlock.hold.SeatUnavailableException;
import com.devisri.seatlock.payment.PaymentService;
import com.devisri.seatlock.show.Seat;
import com.devisri.seatlock.show.SeatRepository;
import com.devisri.seatlock.show.SeatStatus;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.ErrorResponseException;

/**
 * Guest checkout. The guest first locks seats (Redis, 5 minutes); then this creates a PENDING booking that owns
 * those seats in the database until it is paid or expires. Redis coordinates; the database decides.
 */
@Service
public class BookingService {

    /** The booking and whether this request created it (false = the same Idempotency-Key was used before). */
    public record CheckoutResult(CheckoutView checkout, boolean created) {
    }

    private final BookingRepository bookings;
    private final SeatRepository seats;
    private final SeatHoldStore holds;
    private final PaymentService payments;
    private final BookingViews views;
    private final BookingLifecycle lifecycle;
    private final TransactionTemplate transaction;
    private final Clock clock;

    public BookingService(BookingRepository bookings, SeatRepository seats, SeatHoldStore holds, PaymentService payments,
                          BookingViews views, BookingLifecycle lifecycle, TransactionTemplate transaction, Clock clock) {
        this.bookings = bookings;
        this.seats = seats;
        this.holds = holds;
        this.payments = payments;
        this.views = views;
        this.lifecycle = lifecycle;
        this.transaction = transaction;
        this.clock = clock;
    }

    /**
     * Creates the PENDING booking for seats the guest has locked, and its payment order. Retrying with the same
     * Idempotency-Key returns the same booking (and the same order), never a second one.
     */
    public CheckoutResult checkout(UUID guestId, UUID idempotencyKey, CreateBookingRequest request) {
        String guest = guestId.toString();
        String key = idempotencyKey.toString();
        Set<Long> seatIds = new TreeSet<>(request.seatIds());

        Optional<Booking> earlier = bookings.findByIdempotencyKey(key);
        if (earlier.isPresent()) {
            return new CheckoutResult(replay(earlier.get(), request.showId(), guest, seatIds), false);
        }

        List<Seat> wanted = seatsOfShow(request.showId(), seatIds);
        Instant lockEnds = lockedByGuest(wanted, guest);
        int total = wanted.stream().mapToInt(Seat::getPricePaise).sum();
        String labels = wanted.stream()
                .sorted(Comparator.comparing(Seat::getRowLabel).thenComparingInt(Seat::getSeatNumber))
                .map(Seat::label).collect(Collectors.joining(", "));
        Customer customer = new Customer(request.name().strip(), request.email().strip().toLowerCase(), request.phone().strip());

        Booking booking;
        try {
            // The booking ends when the seat lock ends: the guest has the rest of their 5 minutes to pay.
            booking = transaction.execute(tx -> bookings.saveAndFlush(new Booking(References.booking(), request.showId(),
                    guest, key, customer, total, clock.instant(), lockEnds, seatIds, labels)));
        } catch (DataIntegrityViolationException conflict) {
            Optional<Booking> sameKey = bookings.findByIdempotencyKey(key);
            if (sameKey.isPresent()) {
                return new CheckoutResult(replay(sameKey.get(), request.showId(), guest, seatIds), false);
            }
            // booking_seats primary key: another active booking owns one of these seats.
            throw new SeatUnavailableException("Sorry, one of these seats was just booked by someone else");
        }
        return new CheckoutResult(new CheckoutView(views.of(booking), payments.ensureOrder(booking)), true);
    }

    /** The guest gave up at checkout: the booking is CANCELLED and the seats are free at once. */
    public BookingView cancel(String reference, UUID guestId) {
        Booking booking = ownedBy(reference, guestId);
        boolean cancelled = Boolean.TRUE.equals(transaction.execute(tx ->
                lifecycle.close(booking.getId(), BookingStatus.CANCELLED, EnumSet.of(BookingStatus.PENDING))));
        if (!cancelled) {
            throw new ErrorResponseException(HttpStatus.CONFLICT, ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,
                    "Only a booking that is waiting for payment can be cancelled"), null);
        }
        Booking closed = bookings.findById(booking.getId()).orElseThrow();
        lifecycle.afterClosed(closed);
        return views.of(closed);
    }

    /** All bookings of this browser's guest, newest first. */
    public List<BookingView> mine(UUID guestId) {
        return bookings.findByGuestIdOrderByCreatedAtDescIdDesc(guestId.toString()).stream().map(views::of).toList();
    }

    /**
     * A booking by its reference, for the guest who made it, or for anyone who also gives the booking's email
     * address. Every other case gets the same 404, so references and emails can't be probed one by one.
     */
    public BookingView find(String reference, Optional<UUID> guestId, Optional<String> email) {
        Booking booking = bookings.findByReference(reference.strip().toUpperCase())
                .filter(b -> guestId.map(g -> b.getGuestId().equals(g.toString())).orElse(false)
                        || email.map(e -> e.strip().equalsIgnoreCase(b.getCustomerEmail())).orElse(false))
                .orElseThrow(BookingService::notFound);
        return views.of(booking);
    }

    /** The checkout page after a reload: the booking plus its payment order. */
    public CheckoutView checkoutOf(String reference, UUID guestId) {
        Booking booking = ownedBy(reference, guestId);
        return new CheckoutView(views.of(booking), payments.ensureOrder(booking));
    }

    private Booking ownedBy(String reference, UUID guestId) {
        return bookings.findByReference(reference.strip().toUpperCase())
                .filter(b -> b.getGuestId().equals(guestId.toString()))
                .orElseThrow(BookingService::notFound);
    }

    private CheckoutView replay(Booking earlier, long showId, String guest, Set<Long> seatIds) {
        boolean same = earlier.getGuestId().equals(guest) && earlier.getShowId() == showId
                && Booking.canonical(seatIds).equals(earlier.getBookedSeatIds());
        if (!same) {
            throw new IdempotencyKeyReusedException();
        }
        return new CheckoutView(views.of(earlier), payments.ensureOrder(earlier));
    }

    private List<Seat> seatsOfShow(long showId, Set<Long> seatIds) {
        Map<Long, Seat> found = seats.findAllById(seatIds).stream()
                .filter(seat -> seat.getShowId() == showId)
                .collect(Collectors.toMap(Seat::getId, Function.identity()));
        for (Long id : seatIds) {
            if (!found.containsKey(id)) {
                throw new SeatNotFoundException(showId, id);
            }
        }
        return List.copyOf(found.values());
    }

    /** Every seat must be unsold and locked by this guest; returns when the earliest of those locks ends. */
    private Instant lockedByGuest(List<Seat> wanted, String guest) {
        Map<Long, Hold> current = holds.holds(wanted.stream().map(Seat::getId).toList());
        Instant ends = null;
        for (Seat seat : wanted) {
            if (seat.getStatus() == SeatStatus.SOLD) {
                throw new SeatUnavailableException("Seat " + seat.label() + " is already sold");
            }
            Hold hold = current.get(seat.getId());
            if (hold == null || !hold.guestId().equals(guest)) {
                throw new SeatUnavailableException("Seat " + seat.label()
                        + " is not locked for you any more (the 5-minute lock may have run out)");
            }
            ends = ends == null || hold.expiresAt().isBefore(ends) ? hold.expiresAt() : ends;
        }
        return ends;
    }

    private static ErrorResponseException notFound() {
        return new ErrorResponseException(HttpStatus.NOT_FOUND,
                ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, "Booking not found"), null);
    }
}
