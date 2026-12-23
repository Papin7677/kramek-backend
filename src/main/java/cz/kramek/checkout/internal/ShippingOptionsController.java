package cz.kramek.checkout.internal;

import java.util.Arrays;
import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import cz.kramek.checkout.ShippingPrices;
import cz.kramek.order.ShippingMethod;

/** Shipping prices for the checkout page, so the customer sees the full total before ordering. */
@RestController
class ShippingOptionsController {
    record ShippingOption(ShippingMethod method, long priceHal, long freeFromHal) {}

    private final ShippingPrices prices;

    ShippingOptionsController(ShippingPrices prices) { this.prices = prices; }

    @GetMapping("/api/checkout/shipping-options")
    List<ShippingOption> options() {
        return Arrays.stream(ShippingMethod.values()).map(m -> {
            ShippingPrices.Price p = prices.shipping().get(m);
            return new ShippingOption(m, p.priceHal(), p.freeFromHal());
        }).toList();
    }
}
