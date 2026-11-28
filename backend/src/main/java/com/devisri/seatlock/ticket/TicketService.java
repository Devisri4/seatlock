package com.devisri.seatlock.ticket;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import com.devisri.seatlock.booking.Booking;
import com.devisri.seatlock.booking.BookingRepository;
import com.devisri.seatlock.booking.BookingStatus;
import com.devisri.seatlock.booking.BookingViews;
import com.devisri.seatlock.booking.BookingViews.BookingView;
import com.devisri.seatlock.booking.References;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.ErrorResponseException;

/**
 * One ticket per confirmed booking. The ticket reference is random and unguessable (60 bits); its QR code holds
 * only a link to the public ticket page, never the customer's details.
 */
@Service
public class TicketService {

    /** What anyone holding the ticket (or scanning its QR code) may see. No email or phone number. */
    public record TicketView(String ticketReference, String bookingReference, BookingStatus status, String showTitle,
                             String venue, Instant startsAt, String movieSlug, String posterStyle, List<String> seats,
                             int totalPaise, String holderName) {
    }

    private final JdbcTemplate jdbc;
    private final BookingRepository bookings;
    private final BookingViews views;
    private final String siteUrl;

    public TicketService(JdbcTemplate jdbc, BookingRepository bookings, BookingViews views,
                         @Value("${seatlock.site-url}") String siteUrl) {
        this.jdbc = jdbc;
        this.bookings = bookings;
        this.views = views;
        this.siteUrl = siteUrl.strip().replaceAll("/+$", "");
    }

    /** Called inside the confirmation transaction: the ticket exists exactly when the booking is confirmed. */
    public String createFor(long bookingId, Instant now) {
        String reference = References.ticket();
        jdbc.update("insert into tickets (booking_id, ticket_reference, created_at) values (?, ?, ?)",
                bookingId, reference, Timestamp.from(now));
        return reference;
    }

    public TicketView find(String ticketReference) {
        Long bookingId = jdbc.query("select booking_id from tickets where ticket_reference = ?",
                rs -> rs.next() ? rs.getLong(1) : null, ticketReference.strip().toUpperCase());
        if (bookingId == null) {
            throw new ErrorResponseException(HttpStatus.NOT_FOUND,
                    ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, "Ticket not found"), null);
        }
        Booking booking = bookings.findById(bookingId).orElseThrow();
        BookingView view = views.of(booking);
        return new TicketView(view.ticketReference(), view.reference(), view.status(), view.showTitle(), view.venue(),
                view.startsAt(), view.movieSlug(), view.posterStyle(), view.seats(), view.totalPaise(),
                firstName(view.customerName()));
    }

    /** The QR code as a small SVG (sharp at any size, prints well). Encodes the public ticket link. */
    public String qrSvg(String ticketReference) {
        TicketView ticket = find(ticketReference);
        return svg(qrContent(ticket.ticketReference()));
    }

    String qrContent(String ticketReference) {
        boolean usableSite = siteUrl.startsWith("http") && !siteUrl.contains("*") && !siteUrl.contains(",");
        return usableSite ? siteUrl + "/tickets/" + ticketReference : ticketReference;
    }

    static String svg(String content) {
        BitMatrix matrix;
        try {
            matrix = new QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, 0, 0,
                    Map.of(EncodeHintType.MARGIN, 2, EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M));
        } catch (WriterException e) {
            throw new IllegalStateException("Could not draw QR code", e);
        }
        int size = matrix.getWidth();
        StringBuilder path = new StringBuilder();
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                if (matrix.get(x, y)) {
                    path.append('M').append(x).append(' ').append(y).append("h1v1h-1z");
                }
            }
        }
        return """
                <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 %d %d" shape-rendering="crispEdges">\
                <rect width="100%%" height="100%%" fill="#fff"/><path d="%s" fill="#000"/></svg>"""
                .formatted(size, size, path);
    }

    private static String firstName(String name) {
        if (name == null || name.isBlank()) {
            return null;
        }
        return name.strip().split("\\s+")[0];
    }
}
