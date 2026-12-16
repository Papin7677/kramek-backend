package cz.kramek.checkout.internal;

import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import cz.kramek.checkout.CheckoutRequest;
import cz.kramek.checkout.CheckoutResult;
import cz.kramek.checkout.CheckoutService;
import cz.kramek.order.OrderService;
import cz.kramek.order.PlacedOrder;
import jakarta.validation.Valid;

@RestController
class CheckoutController {
    private final CheckoutService checkout;
    private final OrderService orderService;

    CheckoutController(CheckoutService checkout, OrderService orderService) {
        this.checkout = checkout;
        this.orderService = orderService;
    }

    @PostMapping("/api/checkout")
    ResponseEntity<CheckoutResult> checkout(@CookieValue(name = "cart_id", required = false) UUID cartId,
                                            @RequestHeader("Idempotency-Key") UUID key,
                                            @Valid @RequestBody CheckoutRequest request) {
        if (cartId == null) throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "Cart is empty");
        PlacedOrder placed;
        try {
            placed = checkout.placeOrder(cartId, request, key);
        } catch (DataIntegrityViolationException e) {
            // Two copies of the same request arrived together: the unique checkout_key stopped the
            // second insert. Answer with the order the first one created.
            placed = orderService.findByCheckoutKey(key).orElseThrow(() -> e);
        }
        // Part 5 and 6 start the payment here, after the order transaction has committed.
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(new CheckoutResult(placed.number(), placed.token(), placed.paymentMethod(), null));
    }
}
