package cz.kramek.cart;

import java.util.List;

/** The cart as the API and other modules (checkout) see it. All amounts are in haléře. */
public final class CartViews {
    private CartViews() {}

    public record CartLineView(long skuId, String code, String productName, String skuName,
                               long unitPriceHal, int quantity, long lineTotalHal, int available) {}

    public record CartView(List<CartLineView> lines, long itemsTotalHal) {
        public static CartView empty() { return new CartView(List.of(), 0); }
    }
}
