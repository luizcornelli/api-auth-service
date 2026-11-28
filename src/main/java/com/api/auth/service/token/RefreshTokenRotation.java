package com.api.auth.service.token;

import com.api.auth.service.user.User;

public record RefreshTokenRotation(User user, IssuedRefreshToken refreshToken) {
}
