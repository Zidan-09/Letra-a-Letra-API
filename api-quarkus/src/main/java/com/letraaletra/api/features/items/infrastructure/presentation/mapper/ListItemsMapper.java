package com.letraaletra.api.features.items.infrastructure.presentation.mapper;

import com.letraaletra.api.features.items.application.input.ListItemsInput;
import com.letraaletra.api.features.items.application.output.ListItemsOutput;
import com.letraaletra.api.features.items.domain.Item;
import com.letraaletra.api.features.items.domain.ItemKind;
import com.letraaletra.api.features.items.domain.equippable.EquippableCategory;
import com.letraaletra.api.features.items.domain.exception.InvalidItemException;
import com.letraaletra.api.features.items.infrastructure.presentation.dto.response.ItemResponse;
import com.letraaletra.api.shared.domain.AuthenticatedUser;
import com.letraaletra.api.shared.domain.pagination.PageResult;
import com.letraaletra.api.shared.infrastructure.presentation.PageQuery;
import com.letraaletra.api.shared.infrastructure.presentation.dto.response.PageResponse;

public class ListItemsMapper {

    public static ListItemsInput toInput(
            AuthenticatedUser principal,
            String kind,
            String category,
            Boolean available,
            PageQuery.Sanitized pages
    ) {
        return new ListItemsInput(
                principal,
                parseKind(kind),
                parseCategory(category),
                available,
                pages.page(),
                pages.size(),
                pages.sort()
        );
    }

    public static PageResponse<ItemResponse> toResponse(ListItemsOutput output) {
        PageResult<Item> page = output.items();

        return new PageResponse<>(
                page.getContent().stream()
                        .map(ItemResponseMapper::toResponse)
                        .toList(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages(),
                page.isFirst(),
                page.isLast()
        );
    }

    private static ItemKind parseKind(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }

        try {
            return ItemKind.valueOf(raw);
        } catch (IllegalArgumentException e) {
            throw new InvalidItemException();
        }
    }

    private static EquippableCategory parseCategory(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }

        try {
            return EquippableCategory.valueOf(raw);
        } catch (IllegalArgumentException e) {
            throw new InvalidItemException();
        }
    }
}
