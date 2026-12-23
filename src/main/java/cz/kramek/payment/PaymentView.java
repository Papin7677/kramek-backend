package cz.kramek.payment;

import java.time.Instant;
import java.util.List;

public record PaymentView(String provider, String providerPaymentId, String state, long amountHal,
                          Instant createdAt, List<PaymentEvent> events) {
    public record PaymentEvent(String state, Instant receivedAt) {}
}
