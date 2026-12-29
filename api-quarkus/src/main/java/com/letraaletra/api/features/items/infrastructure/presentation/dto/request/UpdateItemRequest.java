package com.letraaletra.api.features.items.infrastructure.presentation.dto.request;

import com.letraaletra.api.features.items.domain.effect.EffectType;
import com.letraaletra.api.features.items.domain.equippable.EquippableCategory;
import com.letraaletra.api.features.items.domain.equippable.EquippableContext;
import org.jboss.resteasy.reactive.RestForm;

public record UpdateItemRequest(
        @RestForm("name")
        String name,

        @RestForm("available")
        Boolean available,

        @RestForm("category")
        EquippableCategory category,

        @RestForm("context")
        EquippableContext context,

        @RestForm("effectKind")
        String effectKind,

        @RestForm("effectType")
        EffectType effectType,

        @RestForm("magnitude")
        Integer magnitude,

        @RestForm("durationMinutes")
        Integer durationMinutes,

        @RestForm("isNewAsset")
        boolean isNewAsset
) {
}
