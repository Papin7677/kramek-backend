package cz.kramek.admin.internal;

import cz.kramek.notification.OutboxEmail;
import cz.kramek.order.OrderSummary;
import cz.kramek.order.OrderView;

/**
 * Hides personal data from the read-only demo login, whose password is public. Strangers may type
 * real addresses into the demo; other strangers must not be able to read them. That includes the
 * order token, because it opens the customer's own order page.
 */
final class Masking {
    private static final String HIDDEN = "•••";
    private static final String UUID = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";

    private Masking() {}

    static String email(String email) {
        return email.charAt(0) + HIDDEN + email.substring(Math.max(1, email.lastIndexOf('@')));
    }

    static OrderSummary summary(OrderSummary s) {
        return new OrderSummary(s.number(), s.status(), email(s.email()), s.paymentMethod(), s.totalGrossHal(), s.createdAt());
    }

    static OrderView order(OrderView o) {
        return new OrderView(o.number(), null, o.status(), email(o.email()), HIDDEN, initial(o.firstName()),
            initial(o.lastName()), o.shippingMethod(), o.packetaPointId(), o.packetaPointName(),
            o.street() == null ? null : HIDDEN, o.city(), o.zip(), o.paymentMethod(), o.itemsGrossHal(),
            o.shippingGrossHal(), o.totalGrossHal(), o.totalVatHal(), o.reservedUntil(), o.createdAt(), o.paidAt(), o.lines());
    }

    static OutboxEmail outbox(OutboxEmail e) {
        return new OutboxEmail(e.id(), email(e.recipient()), e.subject(),
            e.html() == null ? null : e.html().replaceAll(UUID, HIDDEN), e.createdAt());
    }

    private static String initial(String name) { return name.substring(0, 1) + "."; }
}
