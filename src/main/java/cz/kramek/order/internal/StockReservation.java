package cz.kramek.order.internal;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;

/** Stock held for an order until it is paid (consumed) or expires (released). */
@Entity
public class StockReservation {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Order order;
    private long skuId;
    private int quantity;
    private Instant expiresAt;
    private Instant releasedAt;
    private Instant consumedAt;

    protected StockReservation() {}

    private StockReservation(Order order, long skuId, int quantity, Instant expiresAt) {
        this.order = order;
        this.skuId = skuId;
        this.quantity = quantity;
        this.expiresAt = expiresAt;
    }

    public static List<StockReservation> forOrder(Order order, Map<Long, Integer> quantityBySku) {
        return quantityBySku.entrySet().stream()
            .map(e -> new StockReservation(order, e.getKey(), e.getValue(), order.getReservedUntil()))
            .toList();
    }

    public void markReleased() { this.releasedAt = Instant.now(); }

    public void markConsumed() { this.consumedAt = Instant.now(); }

    public long getSkuId() { return skuId; }
    public int getQuantity() { return quantity; }
    public Instant getExpiresAt() { return expiresAt; }
    public Instant getReleasedAt() { return releasedAt; }
    public Instant getConsumedAt() { return consumedAt; }
}
