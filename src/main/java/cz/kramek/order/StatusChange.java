package cz.kramek.order;

import java.time.Instant;

public record StatusChange(OrderStatus from, OrderStatus to, String reason, Instant changedAt) {}
