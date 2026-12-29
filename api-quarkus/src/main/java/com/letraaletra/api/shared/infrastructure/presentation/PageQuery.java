package com.letraaletra.api.shared.infrastructure.presentation;

import com.letraaletra.api.shared.domain.pagination.SortDirection;
import com.letraaletra.api.shared.domain.pagination.SortSpec;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Port Quarkus do {@code Pageables} Spring: le page/size/sort da query
 * (?page=&size=&sort=property,asc|desc) e sanitiza exatamente como o
 * Spring Data + Pageables.sanitize fazia: page clamp >= 0, size default 20
 * (clamp <= 0 -> 20, teto 50), sorts fora da whitelist sao descartados.
 */
public final class PageQuery {

    public static final int DEFAULT_SIZE = 20;
    public static final int MAX_SIZE = 50;

    public record Sanitized(int page, int size, SortSpec sort) {
    }

    private PageQuery() {
    }

    public static Sanitized sanitize(Integer page, Integer size, List<String> sorts, Set<String> allowedSorts) {
        int p = page == null ? 0 : Math.max(0, page);
        int s = size == null || size <= 0 ? DEFAULT_SIZE : Math.min(size, MAX_SIZE);
        return new Sanitized(p, s, parseSorts(sorts, allowedSorts));
    }

    /** Formato Spring Data: sort=prop[,asc|desc] repetivel; direcao omitida = asc. */
    public static SortSpec parseSorts(List<String> sorts, Set<String> allowedSorts) {
        if (sorts == null || sorts.isEmpty() || allowedSorts == null || allowedSorts.isEmpty()) {
            return SortSpec.unsorted();
        }
        List<SortSpec.Order> orders = new ArrayList<>();
        for (String raw : sorts) {
            if (raw == null || raw.isBlank()) {
                continue;
            }
            String[] parts = raw.split(",", 2);
            String property = parts[0].trim();
            if (!allowedSorts.contains(property)) {
                continue;
            }
            if (orders.stream().anyMatch(o -> o.getProperty().equals(property))) {
                continue;
            }
            SortDirection direction = parts.length > 1 && "desc".equalsIgnoreCase(parts[1].trim())
                    ? SortDirection.DESC
                    : SortDirection.ASC;
            orders.add(new SortSpec.Order(property, direction));
        }
        return orders.isEmpty() ? SortSpec.unsorted() : SortSpec.by(orders);
    }
}
