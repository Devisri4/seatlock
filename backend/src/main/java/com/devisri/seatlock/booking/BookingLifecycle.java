package com.devisri.seatlock.booking;

import java.sql.Timestamp;
import java.time.Clock;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import com.devisri.seatlock.hold.Hold;
import com.devisri.seatlock.hold.SeatHoldStore;
import com.devisri.seatlock.live.SeatEvents;
import com.devisri.seatlock.show.Seat;
import com.devisri.seatlock.show.SeatRepository;
import com.devisri.seatlock.show.SeatState;
import com.devisri.seatlock.show.SeatStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * The status changes every part of checkout shares. Each change is ONE conditional SQL update
 * ("... WHERE id = ? AND status IN (...)"): if two requests try to move the same booking at once, the database
 * lets exactly one of them through and the other sees 0 rows changed.
 */
@Component
public class BookingLifecycle {

    private final JdbcTemplate jdbc;
    private final SeatHoldStore holds;
    private final SeatEvents events;
    private final SeatRepository seats;
    private final Clock clock;

    public BookingLifecycle(JdbcTemplate jdbc, SeatHoldStore holds, SeatEvents events, SeatRepository seats, Clock clock) {
        this.jdbc = jdbc;
        this.holds = holds;
        this.events = events;
        this.seats = seats;
        this.clock = clock;
    }

    /**
     * Inside a transaction: moves the booking from one of {@code from} to {@code to} and, in the same transaction,
     * deletes its booking_seats rows so the seats can be booked again. Returns false if the booking was not in one
     * of those states any more (someone else moved it first); then nothing changes.
     */
    public boolean close(long bookingId, BookingStatus to, Set<BookingStatus> from) {
        String placeholders = from.stream().map(s -> "?").collect(Collectors.joining(", "));
        Object[] args = new Object[3 + from.size()];
        args[0] = to.name();
        args[1] = Timestamp.from(clock.instant());
        args[2] = bookingId;
        int i = 3;
        for (BookingStatus status : from) {
            args[i++] = status.name();
        }
        int changed = jdbc.update("update bookings set status = ?, updated_at = ? where id = ? and status in ("
                + placeholders + ")", args);
        if (changed == 0) {
            return false;
        }
        jdbc.update("delete from booking_seats where booking_id = ?", bookingId);
        return true;
    }

    /** After a booking stopped owning its seats: drop the guest's holds and show the seats as free again. */
    public void afterClosed(Booking booking) {
        List<Long> seatIds = seatIds(booking);
        seatIds.forEach(id -> holds.release(id, booking.getGuestId()));
        Map<Long, Hold> stillHeld = holds.holds(seatIds);
        Map<Long, SeatStatus> status = seats.findAllById(seatIds).stream()
                .collect(Collectors.toMap(Seat::getId, Seat::getStatus));
        for (Long seatId : seatIds) {
            if (!stillHeld.containsKey(seatId) && status.get(seatId) == SeatStatus.AVAILABLE) {
                events.seatChanged(booking.getShowId(), seatId, SeatState.AVAILABLE);
            }
        }
    }

    /** After payment confirmed the booking: the holds are no longer needed; everyone sees the seats SOLD. */
    public void afterConfirmed(Booking booking) {
        for (Long seatId : seatIds(booking)) {
            holds.release(seatId, booking.getGuestId());
            events.seatChanged(booking.getShowId(), seatId, SeatState.SOLD);
        }
    }

    static List<Long> seatIds(Booking booking) {
        String ids = booking.getBookedSeatIds();
        if (ids == null || ids.isBlank()) {
            return List.copyOf(booking.getSeatIds());
        }
        return Collections.unmodifiableList(Arrays.stream(ids.split(",")).map(Long::valueOf).toList());
    }
}
