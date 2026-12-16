package cz.kramek.order;

import java.util.UUID;

/** What checkout gets back: enough to show the order page and start a payment. */
public record PlacedOrder(String number, UUID token, PaymentMethod paymentMethod) {}
