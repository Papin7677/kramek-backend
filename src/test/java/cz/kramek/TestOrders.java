package cz.kramek;

import java.util.UUID;

import cz.kramek.cart.CartService;
import cz.kramek.checkout.CheckoutRequest;
import cz.kramek.checkout.CheckoutService;
import cz.kramek.order.PaymentMethod;
import cz.kramek.order.PlacedOrder;
import cz.kramek.order.ShippingMethod;

/** Places orders the short way, for tests about what happens afterwards. */
public final class TestOrders {
    private TestOrders() {}

    public static PlacedOrder place(CartService carts, CheckoutService checkout, long skuId, int qty, PaymentMethod method) {
        UUID cart = carts.create();
        carts.setQuantity(cart, skuId, qty);
        return checkout.placeOrder(cart, new CheckoutRequest("test@example.cz", "+420777123456", "Jana", "Nováková",
            ShippingMethod.PACKETA_HOME, null, null, "Letenská 1", "Praha", "11800", method), UUID.randomUUID());
    }
}
