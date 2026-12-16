package cz.kramek.catalog;

import java.util.List;

/** Some SKUs did not have enough free stock. Runtime, so it rolls back the caller's transaction. */
public class OutOfStockException extends RuntimeException {
    private final List<Long> skuIds;

    public OutOfStockException(List<Long> skuIds) {
        super("Out of stock: " + skuIds);
        this.skuIds = List.copyOf(skuIds);
    }

    public List<Long> skuIds() { return skuIds; }
}
