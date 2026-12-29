package com.letraaletra.api.shared.domain.pagination;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("PageResult e SortSpec")
class PageResultTest {

    @Test
    void emptyPageHasZeroTotalPagesAndIsFirstAndLast() {
        PageResult<String> page = PageResult.of(List.of(), 0, 0, 20);

        assertEquals(0, page.getTotalPages());
        assertTrue(page.isFirst());
        assertTrue(page.isLast());
        assertFalse(page.hasNext());
        assertFalse(page.hasPrevious());
        assertTrue(page.isEmpty());
    }

    @Test
    void derivesNavigationFromMetadata() {
        PageResult<String> page = new PageResult<>(List.of("a"), 25, 1, 10, SortSpec.by("name"));

        assertEquals(3, page.getTotalPages());
        assertFalse(page.isFirst());
        assertFalse(page.isLast());
        assertTrue(page.hasNext());
        assertTrue(page.hasPrevious());
    }

    @Test
    void lastPageHasNoNext() {
        PageResult<String> page = PageResult.of(List.of("a"), 25, 2, 10);

        assertEquals(3, page.getTotalPages());
        assertTrue(page.isLast());
        assertFalse(page.hasNext());
        assertTrue(page.hasPrevious());
    }

    @Test
    void mapPreservesMetadata() {
        PageResult<Integer> page = new PageResult<>(List.of(1, 2), 12, 0, 2, SortSpec.by(SortDirection.DESC, "value"));
        PageResult<String> mapped = page.map(String::valueOf);

        assertEquals(List.of("1", "2"), mapped.getContent());
        assertEquals(12, mapped.getTotalElements());
        assertEquals(6, mapped.getTotalPages());
        assertEquals(0, mapped.getNumber());
        assertEquals(2, mapped.getSize());
        assertEquals(SortSpec.by(SortDirection.DESC, "value"), mapped.getSort());
    }

    @Test
    void unsortedSortSpecHasNoOrders() {
        SortSpec sort = SortSpec.unsorted();

        assertTrue(sort.isUnsorted());
        assertFalse(sort.isSorted());
        assertEquals(List.of(), sort.getOrders());
        assertNull(sort.getOrderFor("name"));
    }

    @Test
    void multiOrderSortSpecKeepsOrderAndSupportsAnd() {
        SortSpec first = SortSpec.by(SortSpec.Order.asc("createdAt"));
        SortSpec combined = first.and(SortSpec.by(SortSpec.Order.desc("eventId")));

        assertTrue(combined.isSorted());
        assertEquals(2, combined.getOrders().size());
        assertEquals("createdAt", combined.getOrders().get(0).getProperty());
        assertEquals(SortDirection.DESC, combined.getOrderFor("eventId").getDirection());
    }

    @Test
    void andDoesNotDuplicateProperties() {
        SortSpec combined = SortSpec.by("name").and(SortSpec.by(SortDirection.DESC, "name", "id"));

        assertEquals(2, combined.getOrders().size());
        assertEquals(SortDirection.ASC, combined.getOrders().get(0).getDirection());
    }

    @Test
    void rejectsInvalidMetadata() {
        assertThrows(IllegalArgumentException.class, () -> PageResult.of(List.of(), -1, 0, 20));
        assertThrows(IllegalArgumentException.class, () -> PageResult.of(List.of(), 0, -1, 20));
        assertThrows(IllegalArgumentException.class, () -> PageResult.of(List.of(), 0, 0, 0));
    }
}
