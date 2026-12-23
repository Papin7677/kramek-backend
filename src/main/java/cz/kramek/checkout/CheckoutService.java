package cz.kramek.checkout;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import cz.kramek.cart.CartService;
import cz.kramek.catalog.CatalogService;
import cz.kramek.catalog.SkuInfo;
import cz.kramek.order.NewOrder;
import cz.kramek.order.NewOrderLine;
import cz.kramek.order.OrderService;
import cz.kramek.order.PlacedOrder;
import cz.kramek.order.ShippingMethod;
import cz.kramek.shared.Money;
import cz.kramek.shared.Vat;
import cz.kramek.shipping.PickupPoint;
import cz.kramek.shipping.ShippingService;

/** Turns a cart into an order: prices it from the catalogue, adds shipping and VAT, hands it to OrderService. */
@Service
public class CheckoutService {
    private final CartService carts;
    private final CatalogService catalog;
    private final OrderService orderService;
    private final ShippingService shippingService;
    private final ShippingPrices shippingPrices;

    CheckoutService(CartService carts, CatalogService catalog, OrderService orderService,
                    ShippingService shippingService, ShippingPrices shippingPrices) {
        this.carts = carts;
        this.catalog = catalog;
        this.orderService = orderService;
        this.shippingService = shippingService;
        this.shippingPrices = shippingPrices;
    }

    public PlacedOrder placeOrder(UUID cartId, CheckoutRequest req, UUID checkoutKey) {
        // A retry after success finds an empty cart, so answer it from the key before looking at the cart.
        var earlier = orderService.findByCheckoutKey(checkoutKey);
        if (earlier.isPresent()) return earlier.get();

        Map<Long, Integer> qty = carts.quantities(cartId);
        if (qty.isEmpty()) throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "Cart is empty");

        Map<Long, SkuInfo> skus = catalog.skuInfo(qty.keySet());       // fresh prices, never the browser's
        List<NewOrderLine> lines = qty.entrySet().stream()
            .map(e -> {
                SkuInfo s = skus.get(e.getKey());
                if (s == null) throw new ResponseStatusException(HttpStatus.CONFLICT, "Cart has a product that is no longer sold");
                long gross = new Money(s.priceGrossHal()).times(e.getValue()).hal();
                return new NewOrderLine(s.id(), s.code(), s.productName() + ", " + s.skuName(), s.priceGrossHal(),
                    e.getValue(), s.vatRate(), gross, Vat.fromGross(gross, s.vatRate()), s.weightGrams());
            })
            .sorted(Comparator.comparing(NewOrderLine::skuCode))
            .toList();

        long items = lines.stream().map(l -> new Money(l.lineGrossHal())).reduce(Money.ZERO, Money::plus).hal();
        long shipping = shippingPrices.priceFor(req.shippingMethod(), items);
        long vat = lines.stream().mapToLong(NewOrderLine::lineVatHal).sum() + shippingVat(shipping, lines);

        // Anyone can send any id, so the server looks the point up itself and stores its real name.
        PickupPoint point = req.shippingMethod() != ShippingMethod.PACKETA_PICKUP ? null
            : shippingService.validatePoint(req.packetaPointId(), req.packetaPointName()).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown pickup point"));

        NewOrder newOrder = new NewOrder(req.email(), req.phone(), req.firstName(), req.lastName(),
            req.shippingMethod(), point == null ? null : point.id(), point == null ? null : point.name(),
            req.street(), req.city(), req.zip(),
            req.paymentMethod(), lines, items, shipping, vat);

        PlacedOrder placed = orderService.place(checkoutKey, newOrder);
        carts.clear(cartId);                                  // only once the order exists
        return placed;
    }

    /** Shipping VAT: split shipping by each rate's share of the goods, then take VAT from each part. */
    static long shippingVat(long shippingHal, List<NewOrderLine> lines) {
        if (shippingHal == 0) return 0;
        Map<Integer, Long> goodsByRate = lines.stream().collect(
            Collectors.groupingBy(NewOrderLine::vatRate, Collectors.summingLong(NewOrderLine::lineGrossHal)));
        return Vat.allocate(shippingHal, goodsByRate).entrySet().stream()
            .mapToLong(e -> Vat.fromGross(e.getValue(), e.getKey())).sum();
    }
}
