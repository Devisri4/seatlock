package com.devisri.seatlock.payment;

import com.devisri.seatlock.booking.References;

/**
 * Stands in for Razorpay when no keys are configured: same ids, same HMAC signatures, no network.
 * The demo page "pays" through POST /api/payments/simulate, which signs a fake payment with this gateway's secret
 * and then goes through exactly the same verification and confirmation code as a real Razorpay payment.
 */
public class SimulatedGateway implements PaymentGateway {

    private final String secret;

    public SimulatedGateway(PaymentProperties properties) {
        this.secret = properties.simulatedSecret();
    }

    @Override
    public String name() {
        return "SIMULATED";
    }

    @Override
    public String publicKeyId() {
        return "";
    }

    @Override
    public String createOrder(String receipt, int amountPaise, String currency) {
        return "order_SIM" + References.random(14);
    }

    @Override
    public boolean isValidPaymentSignature(String orderId, String paymentId, String signature) {
        return Signatures.matches(orderId + "|" + paymentId, secret, signature);
    }

    @Override
    public boolean isValidWebhookSignature(String rawBody, String signature) {
        return Signatures.matches(rawBody, secret, signature);
    }

    @Override
    public String refund(String paymentId, int amountPaise) {
        return "rfnd_SIM" + References.random(14);
    }

    /** What Razorpay Checkout would hand the browser after a successful payment. */
    public SignedPayment pay(String orderId) {
        String paymentId = "pay_SIM" + References.random(14);
        return new SignedPayment(orderId, paymentId, Signatures.hmacSha256Hex(orderId + "|" + paymentId, secret));
    }

    public record SignedPayment(String orderId, String paymentId, String signature) {
    }
}
