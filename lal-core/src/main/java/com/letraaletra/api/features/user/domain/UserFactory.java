package com.letraaletra.api.features.user.domain;

public class UserFactory {
    public static User createLocal(String nickname, String email, String passwordHash) {
        return User.create(
                nickname,
                email,
                passwordHash,
                null
        );
    }

    public static User createGuest(String nickname) {
        return User.create(
                nickname,
                null,
                null,
                null
        );
    }

    public static User createGoogle(String nickname, String email, String googleId) {
        return User.create(
                nickname,
                email,
                null,
                googleId
        );
    }
}