package com.devisri.seatlock.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** The title and summary shown at /swagger-ui.html (the endpoints themselves are read from the controllers). */
@Configuration
public class ApiDocsConfig {

    @Bean
    public OpenAPI seatLockApi() {
        return new OpenAPI().info(new Info()
                .title("SeatLock API")
                .version("2.0")
                .description("""
                        Movie ticket booking where many people can race for the same seat and exactly one gets it.

                        Flow: GET /api/movies → GET /api/movies/{slug} → GET /api/shows/{id} → POST /api/shows/{id}/locks \
                        (all seats or none, 5 minutes) → POST /api/bookings (PENDING, Idempotency-Key) → pay with Razorpay \
                        test mode and POST /api/payments/verify, or POST /api/payments/simulate → GET /api/tickets/{ref}.

                        Guests don't sign up: send a random UUID as X-Guest-Id. Errors are RFC 9457 problem details.""")
                .license(new License().name("Portfolio project").url("https://github.com/Devisri4/seatlock")));
    }
}
