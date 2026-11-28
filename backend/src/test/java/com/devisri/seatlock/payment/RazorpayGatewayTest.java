package com.devisri.seatlock.payment;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/** The Razorpay client against a fake Razorpay server: right URLs, Basic auth, amounts in paise, safe errors. */
class RazorpayGatewayTest {

    static final PaymentProperties KEYS = new PaymentProperties("rzp_test_KEY", "key-secret", "webhook-secret",
            "https://api.razorpay.com/v1", "unused", "INR");

    private MockRestServiceServer razorpay;
    private RazorpayGateway gateway;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        razorpay = MockRestServiceServer.bindTo(builder).build();
        gateway = new RazorpayGateway(KEYS, builder);
    }

    @Test
    void createsAnOrderInPaiseWithBasicAuth() {
        razorpay.expect(requestTo("https://api.razorpay.com/v1/orders"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Basic " + base64("rzp_test_KEY:key-secret")))
                .andExpect(jsonPath("$.amount").value(43_000))
                .andExpect(jsonPath("$.currency").value("INR"))
                .andExpect(jsonPath("$.receipt").value("SL-7K3PQ9XD"))
                .andRespond(withSuccess("{\"id\":\"order_ABC123\",\"status\":\"created\"}", MediaType.APPLICATION_JSON));

        assertThat(gateway.createOrder("SL-7K3PQ9XD", 43_000, "INR")).isEqualTo("order_ABC123");
        razorpay.verify();
    }

    @Test
    void refundsAPaymentInFull() {
        razorpay.expect(requestTo("https://api.razorpay.com/v1/payments/pay_XYZ/refund"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.amount").value(43_000))
                .andRespond(withSuccess("{\"id\":\"rfnd_1\"}", MediaType.APPLICATION_JSON));

        assertThat(gateway.refund("pay_XYZ", 43_000)).isEqualTo("rfnd_1");
    }

    @Test
    void aRazorpayOutageBecomesA502WithoutLeakingTheKeys() {
        razorpay.expect(requestTo("https://api.razorpay.com/v1/orders")).andRespond(withServerError());

        assertThatThrownBy(() -> gateway.createOrder("SL-1", 100, "INR"))
                .isInstanceOf(PaymentGatewayException.class)
                .hasMessageNotContaining("key-secret");
    }

    @Test
    void checksCheckoutSignaturesAsRazorpayDocumentsThem() {
        String valid = Signatures.hmacSha256Hex("order_1|pay_1", "key-secret");

        assertThat(gateway.isValidPaymentSignature("order_1", "pay_1", valid)).isTrue();
        assertThat(gateway.isValidPaymentSignature("order_1", "pay_2", valid)).as("other payment").isFalse();
        assertThat(gateway.isValidPaymentSignature("order_1", "pay_1", Signatures.hmacSha256Hex("order_1|pay_1", "guess")))
                .as("signed with another secret").isFalse();
        assertThat(gateway.isValidPaymentSignature("order_1", "pay_1", null)).isFalse();
    }

    @Test
    void checksWebhookSignaturesWithTheWebhookSecret() {
        String body = "{\"event\":\"payment.captured\"}";

        assertThat(gateway.isValidWebhookSignature(body, Signatures.hmacSha256Hex(body, "webhook-secret"))).isTrue();
        assertThat(gateway.isValidWebhookSignature(body, Signatures.hmacSha256Hex(body, "key-secret"))).isFalse();
        assertThat(gateway.isValidWebhookSignature(body + " ", Signatures.hmacSha256Hex(body, "webhook-secret")))
                .as("one changed byte").isFalse();
    }

    @Test
    void hmacMatchesAPublishedTestVector() {
        // Well-known HMAC-SHA256 example (Wikipedia "HMAC").
        assertThat(Signatures.hmacSha256Hex("The quick brown fox jumps over the lazy dog", "key"))
                .isEqualTo("f7bc83f430538424b13298e6aa6fb143ef4d59a14946175997479dbc2d1a3cd8");
    }

    @Test
    void razorpayIsUsedOnlyWhenKeysAreConfigured() {
        PaymentConfig config = new PaymentConfig();
        PaymentProperties none = new PaymentProperties("", "", "", "https://api.razorpay.com/v1", "s", "INR");

        assertThat(config.paymentGateway(KEYS, RestClient.builder())).isInstanceOf(RazorpayGateway.class);
        assertThat(config.paymentGateway(none, RestClient.builder())).isInstanceOf(SimulatedGateway.class);
        assertThatThrownBy(() -> config.paymentGateway(new PaymentProperties("rzp_test_KEY", "", "", "u", "s", "INR"),
                RestClient.builder())).hasMessageContaining("RAZORPAY_KEY_SECRET");
    }

    private static String base64(String text) {
        return Base64.getEncoder().encodeToString(text.getBytes(StandardCharsets.UTF_8));
    }
}
