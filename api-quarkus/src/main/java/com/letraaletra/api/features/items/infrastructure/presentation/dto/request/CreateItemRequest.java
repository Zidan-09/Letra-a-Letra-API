package com.letraaletra.api.features.items.infrastructure.presentation.dto.request;

import com.letraaletra.api.features.items.domain.ItemKind;
import com.letraaletra.api.features.items.domain.effect.EffectType;
import com.letraaletra.api.features.items.domain.equippable.EquippableCategory;
import com.letraaletra.api.features.items.domain.equippable.EquippableContext;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.jboss.resteasy.reactive.RestForm;

public record CreateItemRequest(
        @NotBlank
        @RestForm("name")
        String name,

        @NotNull
        @RestForm("kind")
        ItemKind kind,

        @RestForm("category")
        EquippableCategory category,

        @RestForm("context")
        EquippableContext context,

        @RestForm("effectKind")
        String effectKind,

        @RestForm("effectType")
        EffectType effectType,

        @Min(1)
        @RestForm("magnitude")
        Integer magnitude,

        @Min(1)
        @RestForm("durationMinutes")
        Integer durationMinutes
) {
}
