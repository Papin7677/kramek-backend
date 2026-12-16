package cz.kramek.checkout;

import java.util.UUID;

import cz.kramek.order.PaymentMethod;

/** The answer to a checkout. gatewayUrl stays null until card payments arrive in Part 6. */
public record CheckoutResult(String orderNumber, UUID token, PaymentMethod paymentMethod, String gatewayUrl) {}
