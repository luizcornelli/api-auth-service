package com.api.auth.service.auth;

import com.api.auth.service.token.AccessTokenService;
import com.api.auth.service.token.InvalidRefreshTokenException;
import com.api.auth.service.token.IssuedRefreshToken;
import com.api.auth.service.token.RefreshTokenService;
import com.api.auth.service.user.User;
import com.api.auth.service.user.UserRepository;
import java.time.Clock;
import java.time.Duration;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AccessTokenService accessTokenService;
    private final RefreshTokenService refreshTokenService;
    private final LockoutProperties lockout;
    private final Clock clock;
    /** Hash usado quando o e-mail não existe, para igualar o tempo de resposta. */
    private final String dummyPasswordHash;

    public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder,
            AccessTokenService accessTokenService, RefreshTokenService refreshTokenService,
            LockoutProperties lockout, Clock clock) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.accessTokenService = accessTokenService;
        this.refreshTokenService = refreshTokenService;
        this.lockout = lockout;
        this.clock = clock;
        this.dummyPasswordHash = passwordEncoder.encode("dummy-password-for-timing");
    }

    /** A falha de login precisa ser persistida, por isso não há rollback em InvalidCredentialsException. */
    @Transactional(noRollbackFor = InvalidCredentialsException.class)
    public TokenResponse login(String email, String password) {
        var user = userRepository.findByEmail(User.normalizeEmail(email)).orElse(null);
        if (user == null) {
            passwordEncoder.matches(password, dummyPasswordHash);
            throw new InvalidCredentialsException();
        }
        var now = clock.instant();
        if (user.isLocked(now)) {
            throw new AccountLockedException(user.getLockedUntil(), now);
        }
        if (!passwordEncoder.matches(password, user.getPasswordHash())) {
            user.registerFailedLogin(lockout.maxAttempts(), lockout.duration(), now);
            userRepository.save(user);
            throw new InvalidCredentialsException();
        }
        user.registerSuccessfulLogin();
        return issueTokens(user, refreshTokenService.issue(user));
    }

    @Transactional(noRollbackFor = InvalidRefreshTokenException.class)
    public TokenResponse refresh(String refreshToken) {
        var rotation = refreshTokenService.rotate(refreshToken);
        return issueTokens(rotation.user(), rotation.refreshToken());
    }

    private TokenResponse issueTokens(User user, IssuedRefreshToken refreshToken) {
        var now = clock.instant();
        var accessToken = accessTokenService.issue(user);
        return new TokenResponse(
                accessToken.value(),
                "Bearer",
                Duration.between(now, accessToken.expiresAt()).toSeconds(),
                refreshToken.value(),
                Duration.between(now, refreshToken.expiresAt()).toSeconds());
    }
}
