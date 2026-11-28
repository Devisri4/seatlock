package com.devisri.seatlock.payment;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

/** 502: the payment provider could not be reached or answered strangely. Safe to retry. */
public class PaymentGatewayException extends ErrorResponseException {

    public PaymentGatewayException(String reason) {
        super(HttpStatus.BAD_GATEWAY, ProblemDetail.forStatusAndDetail(HttpStatus.BAD_GATEWAY,
                "The payment provider is not responding. Please try again in a moment."), null);
        getBody().setProperty("reason", reason);
    }
}
