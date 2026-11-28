package com.devisri.seatlock.booking;

import java.util.List;

import com.devisri.seatlock.booking.BookingViews.BookingView;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public final class BookingDtos {

    private BookingDtos() {
    }

    /** Checkout: the locked seats plus the guest's details. Everything is validated before anything is saved. */
    public record CreateBookingRequest(
            @NotNull Long showId,
            @NotEmpty @Size(max = 10) List<@NotNull Long> seatIds,
            @NotBlank @Pattern(regexp = "^[\\p{L} .'-]{2,80}$", message = "use 2-80 letters") String name,
            @NotBlank @Email @Size(max = 120) String email,
            @NotBlank @Pattern(regexp = "^\\+?[0-9][0-9 -]{6,18}$", message = "use 7-19 digits") String phone) {
    }

    /** What the browser needs to take the payment: Razorpay Checkout options, or the simulated gateway. */
    public record PaymentView(String gateway, String orderId, int amountPaise, String currency, String keyId) {
    }

    public record CheckoutView(BookingView booking, PaymentView payment) {
    }
}
