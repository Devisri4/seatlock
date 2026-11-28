package com.devisri.seatlock.payment;

import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Razorpay's REST API (https://razorpay.com/docs/api/): orders are created with Basic auth (key id + secret);
 * the browser pays in Razorpay Checkout; the server checks every signature. Use test-mode keys (rzp_test_...).
 */
public class RazorpayGateway implements PaymentGateway {

    private final PaymentProperties properties;
    private final RestClient api;

    public RazorpayGateway(PaymentProperties properties, RestClient.Builder builder) {
        this.properties = properties;
        this.api = builder.baseUrl(properties.razorpayBaseUrl())
                .defaultHeaders(h -> h.setBasicAuth(properties.razorpayKeyId(), properties.razorpayKeySecret()))
                .build();
    }

    @Override
    public String name() {
        return "RAZORPAY";
    }

    @Override
    public String publicKeyId() {
        return properties.razorpayKeyId();
    }

    @Override
    public String createOrder(String receipt, int amountPaise, String currency) {
        JsonNode order = call(() -> api.post().uri("/orders").contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("amount", amountPaise, "currency", currency, "receipt", receipt,
                        "notes", Map.of("booking_reference", receipt)))
                .retrieve().body(JsonNode.class));
        return order.get("id").asText();
    }

    @Override
    public boolean isValidPaymentSignature(String orderId, String paymentId, String signature) {
        return Signatures.matches(orderId + "|" + paymentId, properties.razorpayKeySecret(), signature);
    }

    @Override
    public boolean isValidWebhookSignature(String rawBody, String signature) {
        return Signatures.matches(rawBody, properties.razorpayWebhookSecret(), signature);
    }

    @Override
    public String refund(String paymentId, int amountPaise) {
        JsonNode refund = call(() -> api.post().uri("/payments/{id}/refund", paymentId)
                .contentType(MediaType.APPLICATION_JSON).body(Map.of("amount", amountPaise))
                .retrieve().body(JsonNode.class));
        return refund.get("id").asText();
    }

    /** Razorpay errors are reported without the request (which carries the auth header) in the message. */
    private static JsonNode call(java.util.function.Supplier<JsonNode> request) {
        try {
            JsonNode body = request.get();
            if (body == null || body.get("id") == null) {
                throw new PaymentGatewayException("Razorpay answered without an id");
            }
            return body;
        } catch (RestClientException e) {
            throw new PaymentGatewayException("Razorpay request failed: " + e.getClass().getSimpleName());
        }
    }
}
