package com.devisri.seatlock.booking;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import com.devisri.seatlock.catalog.MovieRepository;
import com.devisri.seatlock.show.Seat;
import com.devisri.seatlock.show.SeatRepository;
import com.devisri.seatlock.show.Show;
import com.devisri.seatlock.show.ShowRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Turns a booking row into what the page shows: film, time, venue, seat labels, ticket. */
@Component
public class BookingViews {

    /**
     * A booking as its owner sees it. Customer details are only ever sent to the guest who booked or to someone
     * who proved they know the booking's email address.
     */
    public record BookingView(String reference, BookingStatus status, Long showId, String showTitle, String venue,
                              Instant startsAt, String movieSlug, String posterStyle, List<String> seats,
                              int totalPaise, String currency, Instant createdAt, Instant expiresAt,
                              String customerName, String customerEmail, String customerPhone, String ticketReference) {
    }

    private final ShowRepository shows;
    private final SeatRepository seats;
    private final MovieRepository movies;
    private final JdbcTemplate jdbc;

    public BookingViews(ShowRepository shows, SeatRepository seats, MovieRepository movies, JdbcTemplate jdbc) {
        this.shows = shows;
        this.seats = seats;
        this.movies = movies;
        this.jdbc = jdbc;
    }

    public BookingView of(Booking booking) {
        Show show = shows.findById(booking.getShowId()).orElseThrow();
        var movie = show.getMovieId() == null ? Optional.<com.devisri.seatlock.catalog.Movie>empty()
                : movies.findById(show.getMovieId());
        List<String> labels = booking.getSeatLabels() != null
                ? List.of(booking.getSeatLabels().split(", "))
                : seatLabels(booking); // version-1 bookings: read from booking_seats
        String ticket = jdbc.query("select ticket_reference from tickets where booking_id = ?",
                rs -> rs.next() ? rs.getString(1) : null, booking.getId());
        return new BookingView(booking.getReference(), booking.getStatus(), show.getId(), show.getTitle(), show.getVenue(),
                show.getStartsAt(), movie.map(m -> m.getSlug()).orElse(null),
                movie.map(m -> m.getPosterStyle()).orElse(null), labels, booking.getTotalPaise(), "INR",
                booking.getCreatedAt(), booking.getExpiresAt(), booking.getCustomerName(), booking.getCustomerEmail(),
                booking.getCustomerPhone(), ticket);
    }

    /** "A1", "A2", "B7"... front row first. */
    public List<String> seatLabels(Booking booking) {
        return seats.findAllById(booking.getSeatIds()).stream()
                .sorted(Comparator.comparing(Seat::getRowLabel).thenComparingInt(Seat::getSeatNumber))
                .map(Seat::label)
                .toList();
    }
}
