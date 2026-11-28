package com.api.auth.service.ratelimit;

import com.api.auth.service.common.ApiException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;

public class RateLimitExceededException extends ApiException {

    public RateLimitExceededException(long retryAfterSeconds) {
        super(HttpStatus.TOO_MANY_REQUESTS, "rate-limit-exceeded", "Muitas tentativas",
                "Limite de tentativas de login excedido. Tente novamente mais tarde");
        getBody().setProperty("retryAfterSeconds", retryAfterSeconds);
        getHeaders().set(HttpHeaders.RETRY_AFTER, Long.toString(retryAfterSeconds));
    }
}
