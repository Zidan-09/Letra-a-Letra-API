package com.letraaletra.api.features.user.domain;

public enum AccountType {
    GUEST,
    EMAIL_PASSWORD,
    GOOGLE;

    public static AccountType of(String email, String passwordHash, String googleId) {
        if (passwordHash != null) {
            return EMAIL_PASSWORD;
        }
        if (googleId != null) {
            return GOOGLE;
        }
        return GUEST;
    }
}
