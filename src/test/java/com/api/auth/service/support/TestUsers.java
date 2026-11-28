package com.api.auth.service.support;

import com.api.auth.service.user.Role;
import com.api.auth.service.user.User;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.springframework.test.util.ReflectionTestUtils;

public final class TestUsers {

    private TestUsers() {
    }

    public static User user(String email, Role... roles) {
        var user = new User(email, "{bcrypt}hash", Set.of(roles));
        ReflectionTestUtils.setField(user, "id", UUID.randomUUID());
        ReflectionTestUtils.setField(user, "createdAt", Instant.parse("2026-01-01T00:00:00Z"));
        return user;
    }
}
