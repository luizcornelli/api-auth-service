package com.api.auth.service.support;

import com.api.auth.service.token.JwtProperties;
import java.time.Duration;

public final class TestJwtProperties {

    private TestJwtProperties() {
    }

    public static JwtProperties padrao() {
        return new JwtProperties("http://auth.test", Duration.ofMinutes(15), Duration.ofDays(7), "test-key", null, null);
    }
}
