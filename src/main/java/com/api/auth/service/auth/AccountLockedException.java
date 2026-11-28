package com.api.auth.service.auth;

import com.api.auth.service.common.ApiException;
import java.time.Duration;
import java.time.Instant;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;

public class AccountLockedException extends ApiException {

    public AccountLockedException(Instant lockedUntil, Instant now) {
        super(HttpStatus.LOCKED, "account-locked", "Conta bloqueada",
                "Conta bloqueada temporariamente por excesso de tentativas de login");
        getBody().setProperty("lockedUntil", lockedUntil);
        var seconds = Math.max(1, Duration.between(now, lockedUntil).toSeconds());
        getHeaders().set(HttpHeaders.RETRY_AFTER, Long.toString(seconds));
    }
}
