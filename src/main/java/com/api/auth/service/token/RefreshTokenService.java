package com.api.auth.service.token;

import com.api.auth.service.user.User;
import java.time.Clock;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RefreshTokenService {

    private final RefreshTokenRepository repository;
    private final JwtProperties properties;
    private final Clock clock;

    public RefreshTokenService(RefreshTokenRepository repository, JwtProperties properties, Clock clock) {
        this.repository = repository;
        this.properties = properties;
        this.clock = clock;
    }

    /** Emite um refresh token iniciando uma nova família (novo login). */
    @Transactional
    public IssuedRefreshToken issue(User user) {
        return issue(user, UUID.randomUUID());
    }

    private IssuedRefreshToken issue(User user, UUID familyId) {
        var now = clock.instant();
        var raw = TokenHasher.randomToken();
        var token = repository.save(new RefreshToken(user, familyId, TokenHasher.sha256(raw), now,
                now.plus(properties.refreshTokenTtl())));
        return new IssuedRefreshToken(raw, token.getExpiresAt());
    }
}
