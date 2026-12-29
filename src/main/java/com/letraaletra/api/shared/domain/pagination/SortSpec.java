package com.letraaletra.api.shared.domain.pagination;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * Immutable, ordered list of sorting fields.
 *
 * <p>An empty specification is the equivalent of Spring Data's unsorted
 * {@code Sort}. A field may only appear once, mirroring Spring Data's
 * requirement that duplicate properties are not allowed.</p>
 */
public final class SortSpec {

    private final List<Order> orders;

    private SortSpec(List<Order> orders) {
        this.orders = List.copyOf(orders);
    }

    public static SortSpec unsorted() {
        return new SortSpec(List.of());
    }

    public static SortSpec by(String property) {
        return by(SortDirection.ASC, property);
    }

    public static SortSpec by(SortDirection direction, String... properties) {
        Objects.requireNonNull(direction, "direction");
        Objects.requireNonNull(properties, "properties");
        List<Order> orders = new ArrayList<>(properties.length);
        for (String property : properties) {
            orders.add(new Order(property, direction));
        }
        return new SortSpec(orders);
    }

    public static SortSpec by(Order... orders) {
        Objects.requireNonNull(orders, "orders");
        return new SortSpec(List.of(orders));
    }

    public static SortSpec by(Iterable<Order> orders) {
        Objects.requireNonNull(orders, "orders");
        List<Order> copy = new ArrayList<>();
        orders.forEach(copy::add);
        return new SortSpec(copy);
    }

    public List<Order> getOrders() {
        return orders;
    }

    public List<Order> orders() {
        return orders;
    }

    public Stream<Order> stream() {
        return orders.stream();
    }

    public boolean isUnsorted() {
        return orders.isEmpty();
    }

    public boolean isSorted() {
        return !isUnsorted();
    }

    public Order getOrderFor(String property) {
        Objects.requireNonNull(property, "property");
        for (Order order : orders) {
            if (order.getProperty().equals(property)) {
                return order;
            }
        }
        return null;
    }

    public SortSpec and(SortSpec other) {
        if (other == null || other.isUnsorted()) {
            return this;
        }
        if (isUnsorted()) {
            return other;
        }
        List<Order> merged = new ArrayList<>(orders);
        for (Order otherOrder : other.orders) {
            if (getOrderFor(otherOrder.getProperty()) == null) {
                merged.add(otherOrder);
            }
        }
        return new SortSpec(merged);
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (other == null || getClass() != other.getClass()) {
            return false;
        }
        SortSpec sortSpec = (SortSpec) other;
        return Objects.equals(orders, sortSpec.orders);
    }

    @Override
    public int hashCode() {
        return Objects.hash(orders);
    }

    @Override
    public String toString() {
        return orders.toString();
    }

    public static final class Order {
        private final String property;
        private final SortDirection direction;

        public Order(String property, SortDirection direction) {
            this.property = Objects.requireNonNull(property, "property");
            if (property.isBlank()) {
                throw new IllegalArgumentException("property must not be blank");
            }
            this.direction = Objects.requireNonNull(direction, "direction");
        }

        public static Order asc(String property) {
            return new Order(property, SortDirection.ASC);
        }

        public static Order desc(String property) {
            return new Order(property, SortDirection.DESC);
        }

        public String getProperty() {
            return property;
        }

        public String property() {
            return property;
        }

        public SortDirection getDirection() {
            return direction;
        }

        public SortDirection direction() {
            return direction;
        }

        public boolean isAscending() {
            return direction.isAscending();
        }

        public boolean isDescending() {
            return direction.isDescending();
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) {
                return true;
            }
            if (other == null || getClass() != other.getClass()) {
                return false;
            }
            Order order = (Order) other;
            return Objects.equals(property, order.property) && direction == order.direction;
        }

        @Override
        public int hashCode() {
            return Objects.hash(property, direction);
        }

        @Override
        public String toString() {
            return property + ": " + direction;
        }
    }
}
