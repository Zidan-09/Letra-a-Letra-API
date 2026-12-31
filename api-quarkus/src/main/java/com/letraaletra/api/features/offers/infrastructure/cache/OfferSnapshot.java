package com.letraaletra.api.features.offers.infrastructure.cache;

import com.letraaletra.api.features.offers.domain.CoinType;
import com.letraaletra.api.features.offers.domain.Offer;
import com.letraaletra.api.features.offers.domain.OfferReward;
import com.letraaletra.api.features.reward.domain.HardGemsReward;
import com.letraaletra.api.features.reward.domain.ItemGrantReward;
import com.letraaletra.api.features.reward.domain.Reward;
import com.letraaletra.api.features.reward.domain.SoftCoinsReward;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/** Snapshot serializavel de {@link Offer} (REDIS_CACHE_PLAN.md §6.8). */
public record OfferSnapshot(
        UUID offerId,
        String title,
        CoinType coinType,
        BigDecimal price,
        List<OfferRewardSnapshot> rewards,
        boolean active,
        boolean repeatable,
        boolean hasExpiration,
        LocalDateTime expiresAt,
        LocalDateTime createdAt
) {

    public record OfferRewardSnapshot(UUID offerRewardId, RewardSnapshot reward) {
    }

    public record RewardSnapshot(String type, Integer amount, UUID definitionId, Integer quantity) {
    }

    public static OfferSnapshot fromDomain(Offer offer) {
        List<OfferRewardSnapshot> rewards = offer.getRewards().stream()
                .map(reward -> new OfferRewardSnapshot(
                        reward.offerRewardId(),
                        RewardSnapshotMapper.fromDomain(reward.reward())))
                .toList();
        return new OfferSnapshot(
                offer.getOfferId(),
                offer.getTitle(),
                offer.getCoinType(),
                offer.getPrice(),
                rewards,
                offer.isActive(),
                offer.isRepeatable(),
                offer.isHasExpiration(),
                offer.getExpiresAt(),
                offer.getCreatedAt());
    }

    public Offer toDomain() {
        List<OfferReward> domainRewards = rewards.stream()
                .map(reward -> new OfferReward(
                        reward.offerRewardId(),
                        RewardSnapshotMapper.toDomain(reward.reward())))
                .toList();
        return Offer.restore(
                offerId,
                title,
                coinType,
                price,
                domainRewards,
                active,
                repeatable,
                hasExpiration,
                expiresAt,
                createdAt);
    }

    public static final class RewardSnapshotMapper {

        private RewardSnapshotMapper() {
        }

        public static RewardSnapshot fromDomain(Reward reward) {
            if (reward instanceof SoftCoinsReward soft) {
                return new RewardSnapshot("SOFT_COINS", soft.amount(), null, null);
            }
            if (reward instanceof HardGemsReward hard) {
                return new RewardSnapshot("HARD_GEMS", hard.amount(), null, null);
            }
            if (reward instanceof ItemGrantReward item) {
                return new RewardSnapshot("ITEM_GRANT", null, item.definitionId(), item.quantity());
            }
            throw new IllegalArgumentException("Reward nao suportado no snapshot: " + reward.getClass().getName());
        }

        public static Reward toDomain(RewardSnapshot snapshot) {
            return switch (snapshot.type()) {
                case "SOFT_COINS" -> new SoftCoinsReward(snapshot.amount());
                case "HARD_GEMS" -> new HardGemsReward(snapshot.amount());
                case "ITEM_GRANT" -> new ItemGrantReward(snapshot.definitionId(), snapshot.quantity());
                default -> throw new IllegalArgumentException("Tipo de reward desconhecido no snapshot: " + snapshot.type());
            };
        }
    }
}
