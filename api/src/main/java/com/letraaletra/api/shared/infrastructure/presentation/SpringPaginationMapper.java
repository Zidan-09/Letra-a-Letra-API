package com.letraaletra.api.shared.infrastructure.presentation;

import com.letraaletra.api.shared.domain.pagination.PageResult;
import com.letraaletra.api.shared.domain.pagination.SortDirection;
import com.letraaletra.api.shared.domain.pagination.SortSpec;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.util.List;
import java.util.Set;

/**
 * Bridge between framework-free pagination types and Spring Data types.
 * Lives in infrastructure so Domain/Application never depend on Spring Data.
 */
public final class SpringPaginationMapper {

    private SpringPaginationMapper() {
    }

    public static Sort toSpringSort(SortSpec sort) {
        if (sort == null || sort.isUnsorted()) {
            return Sort.unsorted();
        }
        List<Sort.Order> orders = sort.getOrders().stream()
                .map(order -> new Sort.Order(
                        order.getDirection() == SortDirection.DESC ? Sort.Direction.DESC : Sort.Direction.ASC,
                        order.getProperty()))
                .toList();
        return Sort.by(orders);
    }

    public static SortSpec fromSpringSort(Sort sort) {
        if (sort == null || sort.isUnsorted()) {
            return SortSpec.unsorted();
        }
        List<SortSpec.Order> orders = new java.util.ArrayList<>();
        for (Sort.Order order : sort) {
            orders.add(new SortSpec.Order(
                    order.getProperty(),
                    order.getDirection() == Sort.Direction.DESC ? SortDirection.DESC : SortDirection.ASC));
        }
        return SortSpec.by(orders);
    }

    public static Pageable toPageable(int page, int size, SortSpec sort) {
        return PageRequest.of(page, size, toSpringSort(sort));
    }

    public static <T> PageResult<T> toPageResult(Page<T> page) {
        return new PageResult<>(
                page.getContent(),
                page.getTotalElements(),
                page.getNumber(),
                page.getSize(),
                fromSpringSort(page.getSort()));
    }

    public static <T> Page<T> toSpringPage(PageResult<T> result, Pageable pageable) {
        return new PageImpl<>(result.getContent(), pageable, result.getTotalElements());
    }

    public static SortSpec sanitizeSort(Sort sort, Set<String> allowedSorts) {
        if (sort == null || sort.isUnsorted() || allowedSorts == null || allowedSorts.isEmpty()) {
            return SortSpec.unsorted();
        }
        List<SortSpec.Order> orders = sort.stream()
                .filter(order -> allowedSorts.contains(order.getProperty()))
                .map(order -> new SortSpec.Order(
                        order.getProperty(),
                        order.getDirection() == Sort.Direction.DESC ? SortDirection.DESC : SortDirection.ASC))
                .toList();
        return orders.isEmpty() ? SortSpec.unsorted() : SortSpec.by(orders);
    }
}
