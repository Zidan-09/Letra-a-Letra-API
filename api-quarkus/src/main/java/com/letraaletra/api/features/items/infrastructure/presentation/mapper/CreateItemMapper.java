package com.letraaletra.api.features.items.infrastructure.presentation.mapper;

import com.letraaletra.api.features.items.application.input.CreateItemInput;
import com.letraaletra.api.features.items.application.input.ItemAssetUpload;
import com.letraaletra.api.features.items.application.output.CreateItemOutput;
import com.letraaletra.api.features.items.domain.effect.ItemEffect;
import com.letraaletra.api.features.items.domain.effect.NicknameChangeEffect;
import com.letraaletra.api.features.items.domain.effect.PercentageTimedEffect;
import com.letraaletra.api.features.items.infrastructure.presentation.dto.request.CreateItemRequest;
import com.letraaletra.api.features.items.infrastructure.presentation.dto.response.ItemResponse;
import com.letraaletra.api.shared.domain.AuthenticatedUser;
import org.jboss.resteasy.reactive.multipart.FileUpload;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;

public class CreateItemMapper {
    public static CreateItemInput toInput(
            AuthenticatedUser principal,
            CreateItemRequest request,
            FileUpload asset
    ) {
        return new CreateItemInput(
                principal,
                request.name(),
                request.kind(),
                request.category(),
                request.context(),
                toEffect(request),
                toAsset(asset)
        );
    }

    public static ItemResponse toResponse(CreateItemOutput output) {
        return ItemResponseMapper.toResponse(output.item());
    }

    private static ItemEffect toEffect(CreateItemRequest request) {
        if (request.effectKind() == null || request.effectKind().isBlank()) {
            return null;
        }

        if ("NICKNAME_CHANGE".equals(request.effectKind())) {
            return new NicknameChangeEffect();
        }

        if ("PERCENTAGE_TIMED".equals(request.effectKind())) {
            return new PercentageTimedEffect(request.effectType(), request.magnitude(), request.durationMinutes());
        }

        return null;
    }

    private static ItemAssetUpload toAsset(FileUpload asset) {
        if (asset == null || asset.size() == 0) {
            return null;
        }

        try {
            return new ItemAssetUpload(Files.readAllBytes(asset.uploadedFile()), asset.contentType());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
