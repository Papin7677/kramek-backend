package cz.kramek;

import java.net.URI;
import java.time.Duration;
import java.util.Map;

import org.springframework.boot.context.properties.ConfigurationProperties;

import cz.kramek.order.ShippingMethod;

@ConfigurationProperties("kramek")
public record KramekProperties(URI publicBaseUrl, Reservation reservation, Map<ShippingMethod, Price> shipping) {
    public record Reservation(Duration card, Duration bankTransfer) {}

    /** Shipping price, free once the goods reach freeFromHal. Haléře. */
    public record Price(long priceHal, long freeFromHal) {}
}
