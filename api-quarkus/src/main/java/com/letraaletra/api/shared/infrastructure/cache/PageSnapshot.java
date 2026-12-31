package com.letraaletra.api.shared.infrastructure.cache;

import com.letraaletra.api.shared.domain.pagination.PageResult;
import com.letraaletra.api.shared.domain.pagination.SortDirection;
import com.letraaletra.api.shared.domain.pagination.SortSpec;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * Snapshot serializavel de {@link PageResult} (REDIS_CACHE_PLAN.md Fase 5).
 *
 * <p>O {@code sort} e guardado como chave textual
 * ({@code prop:DIR,prop2:DIR}) na mesma normalizacao de
 * {@link CacheJson#sortKey} e reconstruido na leitura.</p>
 */
public record PageSnapshot<T>(
        List<T> content,
        long totalElements,
        int pageNumber,
        int pageSize,
        String sortKey
) {

    public static <T> PageSnapshot<T> fromPage(PageResult<T> page) {
        return new PageSnapshot<>(
                List.copyOf(page.getContent()),
                page.getTotalElements(),
                page.getPageNumber(),
                page.getPageSize(),
                CacheJson.sortKey(page.getSort()));
    }

    public <U> PageResult<U> toPageResult(Function<T, U> mapper) {
        List<U> mapped = new ArrayList<>(content.size());
        for (T item : content) {
            mapped.add(mapper.apply(item));
        }
        return new PageResult<>(mapped, totalElements, pageNumber, pageSize, parseSort(sortKey));
    }

    public static SortSpec parseSort(String sortKey) {
        if (sortKey == null || sortKey.isBlank()) {
            return SortSpec.unsorted();
        }
        List<SortSpec.Order> orders = new ArrayList<>();
        for (String part : sortKey.split(",")) {
            String[] propertyAndDirection = part.split(":", 2);
            String property = propertyAndDirection[0].trim();
            if (property.isBlank()) {
                continue;
            }
            SortDirection direction = propertyAndDirection.length > 1
                    ? SortDirection.valueOf(propertyAndDirection[1].trim())
                    : SortDirection.ASC;
            orders.add(new SortSpec.Order(property, direction));
        }
        return SortSpec.by(orders);
    }
}
