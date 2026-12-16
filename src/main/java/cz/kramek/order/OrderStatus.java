package cz.kramek.order;

import java.util.Map;
import java.util.Set;

/** Every state an order can be in. The allowed moves live here and nowhere else. */
public enum OrderStatus {
    PENDING_PAYMENT, PAID, PACKED, SHIPPED, DELIVERED, CANCELLED, EXPIRED;

    private static final Map<OrderStatus, Set<OrderStatus>> NEXT = Map.of(
        PENDING_PAYMENT, Set.of(PAID, CANCELLED, EXPIRED),
        EXPIRED,         Set.of(PAID),                 // a late bank transfer still counts
        PAID,            Set.of(PACKED, CANCELLED),
        PACKED,          Set.of(SHIPPED),
        SHIPPED,         Set.of(DELIVERED),
        DELIVERED,       Set.of(),
        CANCELLED,       Set.of());

    public boolean canMoveTo(OrderStatus next) {
        return NEXT.get(this).contains(next);
    }
}
