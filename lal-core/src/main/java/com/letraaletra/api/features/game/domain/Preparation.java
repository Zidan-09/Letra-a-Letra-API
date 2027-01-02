package com.letraaletra.api.features.game.domain;

import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public class Preparation {
    public static final long TIMEOUT_SECONDS = 30;

    private final Instant deadline;
    private final Set<UUID> readyPlayerIds = new HashSet<>();
    private Instant startedAt;

    public Preparation(Instant deadline) {
        this.deadline = deadline;
    }

    public static Preparation startingNow() {
        return new Preparation(Instant.now().plusSeconds(TIMEOUT_SECONDS));
    }

    public boolean markReady(UUID userId) {
        return readyPlayerIds.add(userId);
    }

    public boolean isReady(UUID userId) {
        return readyPlayerIds.contains(userId);
    }

    public boolean allPlayersReady(Iterable<UUID> playerIds) {
        for (UUID playerId : playerIds) {
            if (!readyPlayerIds.contains(playerId)) {
                return false;
            }
        }
        return true;
    }

    public void markStarted(Instant startAt) {
        this.startedAt = startAt;
    }

    public Instant getDeadline() {
        return deadline;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public boolean isExpired(Instant now) {
        return now.isAfter(deadline);
    }
}
