package com.letraaletra.api.features.user.application.output;

public record GoogleAuthData(
        String email,
        String googleId,
        boolean emailVerified
) {
    public GoogleAuthData(String email, String googleId) {
        this(email, googleId, false);
    }
}
