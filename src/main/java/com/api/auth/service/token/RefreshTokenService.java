package com.api.auth.service.token;

import com.api.auth.service.user.User;
import java.time.Clock;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RefreshTokenService {

    private static final Logger log = LoggerFactory.getLogger(RefreshTokenService.class);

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

    /**
     * Troca um refresh token válido por um novo da mesma família. Reapresentar um token já
     * usado indica possível roubo: toda a família é revogada. Não há rollback na exceção para
     * que a revogação seja persistida.
     */
    @Transactional(noRollbackFor = InvalidRefreshTokenException.class)
    public RefreshTokenRotation rotate(String rawToken) {
        var now = clock.instant();
        var current = repository.findForUpdateByTokenHash(TokenHasher.sha256(rawToken))
                .orElseThrow(InvalidRefreshTokenException::new);
        if (current.isUsed()) {
            log.warn("Reuso de refresh token detectado; revogando família {}", current.getFamilyId());
            repository.revokeFamily(current.getFamilyId(), now);
            throw new InvalidRefreshTokenException();
        }
        if (current.isRevoked() || current.isExpired(now)) {
            throw new InvalidRefreshTokenException();
        }
        current.markUsed(now);
        var user = current.getUser();
        return new RefreshTokenRotation(user, issue(user, current.getFamilyId()));
    }

    /** Logout: revoga a família do refresh token, se ele pertencer ao usuário autenticado. */
    @Transactional
    public void revoke(String rawToken, UUID userId) {
        repository.findByTokenHash(TokenHasher.sha256(rawToken))
                .filter(token -> token.getUser().getId().equals(userId))
                .ifPresent(token -> repository.revokeFamily(token.getFamilyId(), clock.instant()));
    }

    private IssuedRefreshToken issue(User user, UUID familyId) {
        var now = clock.instant();
        var raw = TokenHasher.randomToken();
        var token = repository.save(new RefreshToken(user, familyId, TokenHasher.sha256(raw), now,
                now.plus(properties.refreshTokenTtl())));
        return new IssuedRefreshToken(raw, token.getExpiresAt());
    }
}
