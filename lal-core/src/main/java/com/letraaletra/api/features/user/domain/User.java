package com.letraaletra.api.features.user.domain;

import com.letraaletra.api.features.game.domain.exception.GameNotFoundException;
import com.letraaletra.api.features.user.domain.ban.BanInfo;
import com.letraaletra.api.features.user.domain.exception.AccountNotGuestException;
import com.letraaletra.api.features.user.domain.exception.InvalidUserDataException;
import com.letraaletra.api.features.user.domain.exception.UserAlreadyInGameException;
import com.letraaletra.api.features.user.domain.ban.exception.UserAlreadyWasBannedException;
import com.letraaletra.api.features.user.domain.ban.exception.UserDoesNotHaveBanException;
import com.letraaletra.api.features.user.domain.effect.ActiveEffects;
import com.letraaletra.api.features.user.domain.stats.UserStats;
import com.letraaletra.api.features.user.domain.wallet.Wallet;

import java.time.LocalDateTime;
import java.util.UUID;

public class User {
    private final UUID userId;
    private String username;
    private String email;
    private String passwordHash;
    private UUID tokenVersion;
    private String googleId;
    private UUID currentGameId;
    private BanInfo banInfo;
    private final UserStats stats;
    private final Wallet wallet;
    private final ActiveEffects activeEffects;
    private final LocalDateTime createdAt;

    private User(
            UUID userId,
            String username,
            String email,
            String passwordHash,
            UUID tokenVersion,
            String googleId,
            UUID currentGameId,
            BanInfo banInfo,
            UserStats stats,
            Wallet wallet,
            ActiveEffects activeEffects,
            LocalDateTime createdAt
    ) {
        this.userId = userId;
        this.username = username;
        this.email = email;
        this.passwordHash = passwordHash;
        this.tokenVersion = tokenVersion;
        this.googleId = googleId;
        this.currentGameId = currentGameId;
        this.banInfo = banInfo == null ? BanInfo.create() : banInfo;
        this.stats = stats;
        this.wallet = wallet;
        this.activeEffects = activeEffects;
        this.createdAt = createdAt;
    }

    public static User create(
            String username,
            String email,
            String hashPassword,
            String googleId
    ) {
        return new User(
                UUID.randomUUID(),
                username,
                email,
                hashPassword,
                UUID.randomUUID(),
                googleId,
                null,
                BanInfo.create(),
                UserStats.create(),
                Wallet.create(),
                ActiveEffects.create(),
                LocalDateTime.now()
        );
    }

    public static User restore(
            UUID userId,
            String username,
            String email,
            String hashPassword,
            UUID tokenVersion,
            String googleId,
            UUID currentGameId,
            BanInfo banInfo,
            UserStats stats,
            Wallet wallet,
            ActiveEffects activeEffects,
            LocalDateTime createdAt
    ) {
        return new User(
                userId,
                username,
                email,
                hashPassword,
                tokenVersion,
                googleId,
                currentGameId,
                banInfo,
                stats,
                wallet,
                activeEffects,
                createdAt
        );
    }

    public UUID getUserId() {
        return userId;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getEmail() {
        return email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public UUID getTokenVersion() {
        return tokenVersion;
    }

    public String getGoogleId() {
        return googleId;
    }

    public boolean isBanned() {
        return banInfo != null && banInfo.isActive();
    }

    public BanInfo getBanInfo() {
        return banInfo;
    }

    public UserStats getStats() {
        return stats;
    }

    public Wallet getWallet() {
        return wallet;
    }

    public ActiveEffects getActiveEffects() {
        return activeEffects;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public boolean isNotInGame() {
        return currentGameId == null;
    }

    public UUID getCurrentGameId() {
        return currentGameId;
    }

    public void enterGame(UUID gameId) {
        if (gameId == null || gameId.toString().isBlank()) {
            throw new GameNotFoundException();
        }

        if (this.currentGameId != null) {
            throw new UserAlreadyInGameException();
        }

        this.currentGameId = gameId;
    }

    public void leaveGame() {
        this.currentGameId = null;
    }

    public void registerMatchResult(boolean isWinner) {
        if (isWinner) {
            stats.registerWin();
        } else {
            stats.registerLose();
        }
    }

    public void setTokenVersion(UUID tokenVersion) {
        this.tokenVersion = tokenVersion;
    }

    public void changePassword(String newPasswordHash) {
        this.passwordHash = newPasswordHash;
    }

    public boolean isGuest() {
        return email == null && passwordHash == null && googleId == null;
    }

    public AccountType getAccountType() {
        return AccountType.of(email, passwordHash, googleId);
    }

    public void linkEmailPassword(String email, String passwordHash) {
        requireGuest();
        requireIdentityArgument(email);
        requireIdentityArgument(passwordHash);
        this.email = email;
        this.passwordHash = passwordHash;
    }

    public void linkGoogle(String email, String googleId) {
        requireGuest();
        requireIdentityArgument(email);
        requireIdentityArgument(googleId);
        this.email = email;
        this.googleId = googleId;
    }

    private void requireGuest() {
        if (!isGuest()) {
            throw new AccountNotGuestException();
        }
    }

    private static void requireIdentityArgument(String value) {
        if (value == null || value.isBlank()) {
            throw new InvalidUserDataException();
        }
    }

    public void ban(LocalDateTime expiresAt, String reason) {
        if (isBanned()) {
            throw new UserAlreadyWasBannedException();
        }

        banInfo = BanInfo.ban(expiresAt, reason);
    }

    public void unban() {
        if (!isBanned()) {
            throw new UserDoesNotHaveBanException();
        }

        banInfo = BanInfo.create();
    }
}
