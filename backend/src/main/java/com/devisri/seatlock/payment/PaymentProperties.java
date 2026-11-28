package com.devisri.seatlock.payment;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Razorpay test-mode keys come from environment variables (never from code). Without a key id the built-in
 * simulated gateway is used, whose secret is not a real secret: it only signs fake demo payments.
 */
@ConfigurationProperties("seatlock.payments")
public record PaymentProperties(
        @DefaultValue("") String razorpayKeyId,
        @DefaultValue("") String razorpayKeySecret,
        @DefaultValue("") String razorpayWebhookSecret,
        @DefaultValue("https://api.razorpay.com/v1") String razorpayBaseUrl,
        @DefaultValue("seatlock-simulated-gateway") String simulatedSecret,
        @DefaultValue("INR") String currency) {

    public boolean razorpayConfigured() {
        return !razorpayKeyId.isBlank();
    }
}
