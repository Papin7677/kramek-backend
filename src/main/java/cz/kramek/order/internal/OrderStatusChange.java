package cz.kramek.order.internal;

import java.time.Instant;

import cz.kramek.order.OrderStatus;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** One row of order_status_history: who moved where, why and when. */
@Entity
@Table(name = "order_status_history")
public class OrderStatusChange {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Order order;
    @Enumerated(EnumType.STRING)
    private OrderStatus fromStatus;          // null for the first row
    @Enumerated(EnumType.STRING)
    private OrderStatus toStatus;
    private String reason;
    private Instant changedAt;

    protected OrderStatusChange() {}

    OrderStatusChange(Order order, OrderStatus from, OrderStatus to, String reason) {
        this.order = order;
        this.fromStatus = from;
        this.toStatus = to;
        this.reason = reason;
        this.changedAt = Instant.now();
    }

    public OrderStatus getFromStatus() { return fromStatus; }
    public OrderStatus getToStatus() { return toStatus; }
    public String getReason() { return reason; }
    public Instant getChangedAt() { return changedAt; }
}
