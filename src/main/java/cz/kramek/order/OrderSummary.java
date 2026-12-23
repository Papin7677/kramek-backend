package cz.kramek.order;

import java.time.Instant;

public record OrderSummary(String number, OrderStatus status, String email, PaymentMethod paymentMethod,
                           long totalGrossHal, Instant createdAt) {}
