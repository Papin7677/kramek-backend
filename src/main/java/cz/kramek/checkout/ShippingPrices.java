package cz.kramek.checkout;

import java.util.Map;

import org.springframework.boot.context.properties.ConfigurationProperties;

import cz.kramek.order.ShippingMethod;

/** Shipping prices from kramek.shipping. Lives here, not in the root package, so modules don't form a cycle. */
@ConfigurationProperties("kramek")
public record ShippingPrices(Map<ShippingMethod, Price> shipping) {

    /** Free once the goods reach freeFromHal. Haléře. */
    public record Price(long priceHal, long freeFromHal) {}

    public long priceFor(ShippingMethod method, long itemsHal) {
        Price price = shipping.get(method);
        if (price == null) throw new IllegalStateException("No shipping price configured for " + method);
        return itemsHal >= price.freeFromHal() ? 0 : price.priceHal();
    }
}
