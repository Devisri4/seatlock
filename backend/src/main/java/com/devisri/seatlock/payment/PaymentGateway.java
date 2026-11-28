package com.devisri.seatlock.payment;

/**
 * The payment provider. {@link RazorpayGateway} in production (test mode: no real money),
 * {@link SimulatedGateway} locally, in tests and until Razorpay keys are configured. Both check signatures
 * the same way Razorpay specifies, so the server never trusts the browser's "payment succeeded".
 */
public interface PaymentGateway {

    /** "RAZORPAY" or "SIMULATED"; stored with each payment. */
    String name();

    /** The public key the browser needs to open Razorpay Checkout; empty for the simulated gateway. */
    String publicKeyId();

    /** Creates an order for this amount and returns its id (e.g. order_Mx3...). */
    String createOrder(String receipt, int amountPaise, String currency);

    /** Checks the signature the browser got from Checkout: HMAC-SHA256(orderId + "|" + paymentId, key secret). */
    boolean isValidPaymentSignature(String orderId, String paymentId, String signature);

    /** Checks a webhook's X-Razorpay-Signature: HMAC-SHA256(raw request body, webhook secret). */
    boolean isValidWebhookSignature(String rawBody, String signature);

    /** Refunds a captured payment in full and returns the refund id. */
    String refund(String paymentId, int amountPaise);
}
