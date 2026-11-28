package com.devisri.seatlock.payment;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

/** Razorpay when RAZORPAY_KEY_ID is set, otherwise the simulated gateway. */
@Configuration
public class PaymentConfig {

    private static final Logger log = LoggerFactory.getLogger(PaymentConfig.class);

    @Bean
    public PaymentGateway paymentGateway(PaymentProperties properties, RestClient.Builder builder) {
        if (properties.razorpayConfigured()) {
            if (properties.razorpayKeySecret().isBlank()) {
                throw new IllegalStateException("RAZORPAY_KEY_ID is set but RAZORPAY_KEY_SECRET is empty");
            }
            if (!properties.razorpayKeyId().startsWith("rzp_test_")) {
                log.warn("Razorpay key is not a test-mode key; SeatLock is a demo and should use rzp_test_ keys");
            }
            log.info("Payments: Razorpay ({})", properties.razorpayKeyId().startsWith("rzp_test_") ? "test mode" : "live");
            return new RazorpayGateway(properties, builder);
        }
        log.info("Payments: simulated gateway (set RAZORPAY_KEY_ID and RAZORPAY_KEY_SECRET to use Razorpay test mode)");
        return new SimulatedGateway(properties);
    }
}
