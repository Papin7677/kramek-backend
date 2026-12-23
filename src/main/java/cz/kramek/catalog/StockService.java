package cz.kramek.catalog;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import cz.kramek.catalog.internal.SkuRepository;

/**
 * Reserves, releases and consumes stock. Every method demands an existing transaction
 * (MANDATORY), so stock can only change together with the order that owns the change.
 */
@Service
public class StockService {
    private final SkuRepository skus;

    StockService(SkuRepository skus) { this.skus = skus; }

    /** Reserves every quantity or nothing: a shortage throws and rolls the whole transaction back. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void reserve(Map<Long, Integer> quantityBySku) {
        List<Long> missing = new ArrayList<>();
        // Ascending SKU id: every buyer locks rows in the same order, so two carts can't deadlock.
        new TreeMap<>(quantityBySku).forEach((skuId, qty) -> {
            if (skus.tryReserve(skuId, qty) == 0) missing.add(skuId);
        });
        if (!missing.isEmpty()) throw new OutOfStockException(missing);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void release(long skuId, int qty) {
        if (skus.release(skuId, qty) == 0) throw new IllegalStateException("Nothing reserved for SKU " + skuId);
    }

    /** Puts sold goods back on the shelf after a paid order was cancelled. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void restock(long skuId, int qty) {
        if (skus.restock(skuId, qty) == 0) throw new IllegalStateException("Unknown SKU " + skuId);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void consume(long skuId, int qty) {
        if (skus.consume(skuId, qty) == 0) throw new IllegalStateException("Nothing reserved for SKU " + skuId);
    }
}
