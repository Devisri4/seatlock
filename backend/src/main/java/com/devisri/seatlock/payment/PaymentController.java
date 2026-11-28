package com.devisri.seatlock.payment;

import java.util.Map;
import java.util.UUID;

import com.devisri.seatlock.hold.HoldController;
import com.devisri.seatlock.payment.PaymentService.PaymentResult;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class PaymentController {

    /** What Razorpay Checkout gives the browser after a successful payment. */
    public record VerifyRequest(@NotBlank String orderId, @NotBlank String paymentId, @NotBlank String signature) {
    }

    /** Demo payments while Razorpay isn't configured: SUCCESS or FAILURE. */
    public record SimulateRequest(@NotBlank String bookingReference,
                                  @NotBlank @Pattern(regexp = "SUCCESS|FAILURE") String outcome) {
    }

    private final PaymentService service;

    public PaymentController(PaymentService service) {
        this.service = service;
    }

    /** The browser's report after Razorpay Checkout. Safe to call more than once: the answer is always the same. */
    @PostMapping("/api/payments/verify")
    public PaymentResult verify(@Valid @RequestBody VerifyRequest request) {
        return service.verify(request.orderId(), request.paymentId(), request.signature());
    }

    @PostMapping("/api/payments/simulate")
    public PaymentResult simulate(@RequestHeader(HoldController.GUEST_HEADER) UUID guestId,
                                  @Valid @RequestBody SimulateRequest request) {
        return service.simulate(request.bookingReference(), guestId, "SUCCESS".equals(request.outcome()));
    }

    /**
     * Razorpay's server-to-server notification. The body is read as raw text because the signature covers the exact
     * bytes Razorpay sent; parsing first and re-serialising could change them.
     */
    @PostMapping("/api/payments/webhook")
    public Map<String, String> webhook(@RequestBody String rawBody,
                                       @RequestHeader(value = "X-Razorpay-Signature", required = false) String signature,
                                       @RequestHeader(value = "X-Razorpay-Event-Id", required = false) String eventId) {
        return Map.of("status", service.webhook(rawBody, signature, eventId));
    }
}
