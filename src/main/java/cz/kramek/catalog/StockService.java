package cz.kramek.catalog;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import cz.kramek.catalog.internal.SkuRepository;

/**
 * Reserves, releases and consumes stock. Those methods demand an existing transaction
 * (MANDATORY), so stock can only change together with the order that owns the change.
 */
@Service
public class StockService {
    private final SkuRepository skus;

    private final JdbcClient jdbc;

    StockService(SkuRepository skus, JdbcClient jdbc) {
        this.skus = skus;
        this.jdbc = jdbc;
    }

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

    /** Every SKU with its stock, for the admin. */
    @Transactional(readOnly = true)
    public List<StockView> overview() {
        return jdbc.sql("""
            select s.id as sku_id, s.code, p.name || ', ' || s.name as name, s.stock_on_hand, s.stock_reserved,
                   s.stock_on_hand - s.stock_reserved as available
              from sku s join product p on p.id = s.product_id
             where p.active order by p.name, s.code
            """).query(StockView.class).list();
    }

    /** Sets the counted stock. False when customers have already reserved more than that. */
    @Transactional
    public boolean setOnHand(long skuId, int stockOnHand) {
        return skus.setOnHand(skuId, stockOnHand) == 1;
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
