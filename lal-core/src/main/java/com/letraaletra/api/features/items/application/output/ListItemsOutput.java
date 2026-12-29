package com.letraaletra.api.features.items.application.output;

import com.letraaletra.api.features.items.domain.Item;
import com.letraaletra.api.shared.domain.pagination.PageResult;

public record ListItemsOutput(
        PageResult<Item> items
) {
}
