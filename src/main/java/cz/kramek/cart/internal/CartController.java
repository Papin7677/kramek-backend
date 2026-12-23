package cz.kramek.cart.internal;

import java.time.Duration;
import java.util.UUID;

import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import cz.kramek.cart.CartService;
import cz.kramek.cart.CartViews.CartView;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

@RestController
@RequestMapping("/api/cart")
class CartController {
    static final String COOKIE = "cart_id";
    private final CartService carts;

    CartController(CartService carts) { this.carts = carts; }

    record QuantityRequest(@Min(1) @Max(99) int quantity) {}

    @GetMapping
    CartView get(@CookieValue(name = COOKIE, required = false) UUID cartId) {
        return cartId == null || !carts.exists(cartId) ? CartView.empty() : carts.view(cartId);
    }

    @PutMapping("/lines/{skuId}")
    CartView setQuantity(@CookieValue(name = COOKIE, required = false) UUID cartId,
                         @PathVariable long skuId,
                         @Valid @RequestBody QuantityRequest body,
                         HttpServletRequest request, HttpServletResponse response) {
        UUID id = cartId != null && carts.exists(cartId) ? cartId : carts.create();
        if (!id.equals(cartId)) {
            // HttpOnly: JavaScript can't read it. SameSite=Lax: not sent on cross-site form posts.
            // Secure whenever the customer came over https.
            response.addHeader(HttpHeaders.SET_COOKIE, ResponseCookie.from(COOKIE, id.toString())
                .httpOnly(true).secure(request.isSecure()).sameSite("Lax").path("/").maxAge(Duration.ofDays(30)).build().toString());
        }
        carts.setQuantity(id, skuId, body.quantity());
        return carts.view(id);
    }

    @DeleteMapping("/lines/{skuId}")
    CartView remove(@CookieValue(name = COOKIE, required = false) UUID cartId, @PathVariable long skuId) {
        if (cartId == null) return CartView.empty();
        carts.removeLine(cartId, skuId);
        return carts.view(cartId);
    }
}
