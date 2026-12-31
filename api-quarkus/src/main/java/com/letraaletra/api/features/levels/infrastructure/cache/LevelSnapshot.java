package com.letraaletra.api.features.levels.infrastructure.cache;

import com.letraaletra.api.features.levels.domain.Level;
import com.letraaletra.api.features.levels.domain.LevelReward;
import com.letraaletra.api.features.offers.infrastructure.cache.OfferSnapshot;
import com.letraaletra.api.features.reward.domain.Reward;

import java.util.List;
import java.util.UUID;

/** Snapshot serializavel de {@link Level} (REDIS_CACHE_PLAN.md §6.8). */
public record LevelSnapshot(
        UUID levelId,
        int level,
        List<LevelRewardSnapshot> rewards
) {

    public record LevelRewardSnapshot(UUID levelRewardId, OfferSnapshot.RewardSnapshot reward) {
    }

    public static LevelSnapshot fromDomain(Level level) {
        List<LevelRewardSnapshot> rewards = level.getRewards() == null
                ? List.of()
                : level.getRewards().stream()
                        .map(reward -> new LevelRewardSnapshot(
                                reward.levelRewardId(),
                                OfferSnapshot.RewardSnapshotMapper.fromDomain(reward.reward())))
                        .toList();
        return new LevelSnapshot(level.getLevelId(), level.getLevel(), rewards);
    }

    public Level toDomain() {
        List<LevelReward> domainRewards = rewards == null
                ? List.of()
                : rewards.stream()
                        .map(reward -> new LevelReward(
                                reward.levelRewardId(),
                                OfferSnapshot.RewardSnapshotMapper.toDomain(reward.reward())))
                        .toList();
        return new Level(levelId, level, domainRewards);
    }
}
