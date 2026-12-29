package com.letraaletra.api.shared.domain.pagination;

import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Immutable page of domain results.
 *
 * <p>{@code totalPages}, {@code first}, {@code last}, {@code hasNext()} and
 * {@code hasPrevious()} follow the same mathematics as Spring Data's
 * {@code Page}; the content is copied and an element-wise mapping creates a
 * new result with identical pagination metadata.</p>
 */
public final class PageResult<T> {

    private final List<T> content;
    private final long totalElements;
    private final int pageNumber;
    private final int pageSize;
    private final SortSpec sort;

    public PageResult(List<T> content, long totalElements, int pageNumber, int pageSize, SortSpec sort) {
        this.content = List.copyOf(Objects.requireNonNull(content, "content"));
        if (totalElements < 0) {
            throw new IllegalArgumentException("totalElements must not be negative");
        }
        if (pageNumber < 0) {
            throw new IllegalArgumentException("pageNumber must not be negative");
        }
        if (pageSize < 1) {
            throw new IllegalArgumentException("pageSize must be positive");
        }
        this.totalElements = totalElements;
        this.pageNumber = pageNumber;
        this.pageSize = pageSize;
        this.sort = sort == null ? SortSpec.unsorted() : sort;
    }

    public static <T> PageResult<T> of(List<T> content, long totalElements, int pageNumber, int pageSize) {
        return new PageResult<>(content, totalElements, pageNumber, pageSize, SortSpec.unsorted());
    }

    public static <T> PageResult<T> of(List<T> content, long totalElements, int pageNumber, int pageSize, SortSpec sort) {
        return new PageResult<>(content, totalElements, pageNumber, pageSize, sort);
    }

    public <U> PageResult<U> map(Function<? super T, ? extends U> mapper) {
        Objects.requireNonNull(mapper, "mapper");
        List<U> mapped = content.stream().map(mapper).collect(Collectors.toList());
        return new PageResult<>(mapped, totalElements, pageNumber, pageSize, sort);
    }

    public List<T> getContent() {
        return content;
    }

    public List<T> content() {
        return content;
    }

    public long getTotalElements() {
        return totalElements;
    }

    public int getTotalPages() {
        if (pageSize == 0) {
            return 1;
        }
        return (int) Math.ceil((double) totalElements / (double) pageSize);
    }

    public int getNumber() {
        return pageNumber;
    }

    public int getPageNumber() {
        return pageNumber;
    }

    public int page() {
        return pageNumber;
    }

    public int getSize() {
        return pageSize;
    }

    public int getPageSize() {
        return pageSize;
    }

    public int size() {
        return pageSize;
    }

    public SortSpec getSort() {
        return sort;
    }

    public SortSpec getSortSpec() {
        return sort;
    }

    public SortSpec sort() {
        return sort;
    }

    public boolean isFirst() {
        return pageNumber == 0;
    }

    public boolean isLast() {
        return !hasNext();
    }

    public boolean hasNext() {
        return pageNumber + 1 < getTotalPages();
    }

    public boolean hasPrevious() {
        return pageNumber > 0;
    }

    public boolean isEmpty() {
        return content.isEmpty();
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (other == null || getClass() != other.getClass()) {
            return false;
        }
        PageResult<?> pageResult = (PageResult<?>) other;
        return totalElements == pageResult.totalElements
                && pageNumber == pageResult.pageNumber
                && pageSize == pageResult.pageSize
                && Objects.equals(content, pageResult.content)
                && Objects.equals(sort, pageResult.sort);
    }

    @Override
    public int hashCode() {
        return Objects.hash(content, totalElements, pageNumber, pageSize, sort);
    }

    @Override
    public String toString() {
        return "PageResult[content=" + content
                + ", totalElements=" + totalElements
                + ", pageNumber=" + pageNumber
                + ", pageSize=" + pageSize
                + ", sort=" + sort + ']';
    }
}
