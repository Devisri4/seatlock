package com.devisri.seatlock.booking;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.devisri.seatlock.booking.BookingDtos.CheckoutView;
import com.devisri.seatlock.booking.BookingDtos.CreateBookingRequest;
import com.devisri.seatlock.booking.BookingService.CheckoutResult;
import com.devisri.seatlock.booking.BookingViews.BookingView;
import com.devisri.seatlock.hold.HoldController;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class BookingController {

    /** The browser makes one key per checkout and sends it with every retry of the same checkout. */
    public static final String IDEMPOTENCY_HEADER = "Idempotency-Key";

    private final BookingService service;

    public BookingController(BookingService service) {
        this.service = service;
    }

    /** Checkout: a PENDING booking for the locked seats plus its payment order. 201 new, 200 same key as before. */
    @PostMapping("/api/bookings")
    public ResponseEntity<CheckoutView> checkout(@RequestHeader(HoldController.GUEST_HEADER) UUID guestId,
                                                 @RequestHeader(IDEMPOTENCY_HEADER) UUID idempotencyKey,
                                                 @Valid @RequestBody CreateBookingRequest request) {
        CheckoutResult result = service.checkout(guestId, idempotencyKey, request);
        return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK).body(result.checkout());
    }

    @GetMapping("/api/bookings/mine")
    public List<BookingView> mine(@RequestHeader(HoldController.GUEST_HEADER) UUID guestId) {
        return service.mine(guestId);
    }

    /** "Find my booking": by reference, for the guest who booked or anyone who also knows the booking's email. */
    @GetMapping("/api/bookings/{reference}")
    public BookingView find(@PathVariable String reference,
                            @RequestHeader(value = HoldController.GUEST_HEADER, required = false) UUID guestId,
                            @RequestParam(required = false) String email) {
        return service.find(reference, Optional.ofNullable(guestId), Optional.ofNullable(email));
    }

    /** The checkout page again after a reload: booking + payment order (owner only). */
    @GetMapping("/api/bookings/{reference}/checkout")
    public CheckoutView checkoutOf(@PathVariable String reference,
                                   @RequestHeader(HoldController.GUEST_HEADER) UUID guestId) {
        return service.checkoutOf(reference, guestId);
    }

    /** Give up a booking that is still waiting for payment; the seats are freed at once. */
    @DeleteMapping("/api/bookings/{reference}")
    public BookingView cancel(@PathVariable String reference, @RequestHeader(HoldController.GUEST_HEADER) UUID guestId) {
        return service.cancel(reference, guestId);
    }
}
