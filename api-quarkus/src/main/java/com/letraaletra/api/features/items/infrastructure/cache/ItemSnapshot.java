package com.letraaletra.api.features.items.infrastructure.cache;

import com.letraaletra.api.features.items.domain.Item;
import com.letraaletra.api.features.items.domain.ItemKind;
import com.letraaletra.api.features.items.domain.consumable.ConsumableItem;
import com.letraaletra.api.features.items.domain.effect.EffectType;
import com.letraaletra.api.features.items.domain.effect.ItemEffect;
import com.letraaletra.api.features.items.domain.effect.NicknameChangeEffect;
import com.letraaletra.api.features.items.domain.effect.PercentageTimedEffect;
import com.letraaletra.api.features.items.domain.equippable.EquippableCategory;
import com.letraaletra.api.features.items.domain.equippable.EquippableContext;
import com.letraaletra.api.features.items.domain.equippable.EquippableItem;

import java.util.UUID;

/**
 * Snapshot serializavel de {@link Item} para o cache de catalogo
 * (REDIS_CACHE_PLAN.md §6.4-A/§6.8). Campos de dominio escritos; reconstrucao
 * via {@code restore(...)} dos subtipos.
 */
public record ItemSnapshot(
        UUID id,
        String name,
        int version,
        boolean available,
        ItemKind kind,
        EquippableContext context,
        EquippableCategory category,
        String assetPath,
        EffectType effectType,
        Integer effectMagnitude,
        Integer effectDurationMinutes
) {

    public static ItemSnapshot fromDomain(Item item) {
        if (item instanceof EquippableItem equippable) {
            return new ItemSnapshot(
                    equippable.getId(),
                    equippable.getName(),
                    equippable.getVersion(),
                    equippable.isAvailable(),
                    ItemKind.EQUIPPABLE,
                    equippable.getContext(),
                    equippable.getCategory(),
                    equippable.getAssetPath(),
                    null,
                    null,
                    null);
        }
        if (item instanceof ConsumableItem consumable) {
            ItemEffect effect = consumable.getEffect();
            EffectType effectType = null;
            Integer magnitude = null;
            Integer durationMinutes = null;
            if (effect instanceof PercentageTimedEffect timed) {
                effectType = timed.type();
                magnitude = timed.magnitude();
                durationMinutes = timed.durationMinutes();
            } else if (effect instanceof NicknameChangeEffect) {
                effectType = EffectType.NICKNAME_CHANGE_GRANT;
            }
            return new ItemSnapshot(
                    consumable.getId(),
                    consumable.getName(),
                    consumable.getVersion(),
                    consumable.isAvailable(),
                    ItemKind.CONSUMABLE,
                    null,
                    null,
                    null,
                    effectType,
                    magnitude,
                    durationMinutes);
        }
        throw new IllegalArgumentException("Subtipo de Item nao suportado no snapshot: " + item.getClass().getName());
    }

    public Item toDomain() {
        if (kind == ItemKind.EQUIPPABLE) {
            return EquippableItem.restore(id, name, version, available, context, category, assetPath);
        }
        ItemEffect effect;
        if (effectType == EffectType.NICKNAME_CHANGE_GRANT) {
            effect = new NicknameChangeEffect();
        } else {
            effect = new PercentageTimedEffect(
                    effectType,
                    effectMagnitude == null ? 0 : effectMagnitude,
                    effectDurationMinutes == null ? 0 : effectDurationMinutes);
        }
        return ConsumableItem.restore(id, name, version, available, effect);
    }
}
