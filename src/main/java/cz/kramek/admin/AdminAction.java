package cz.kramek.admin;

import static cz.kramek.order.OrderStatus.CANCELLED;
import static cz.kramek.order.OrderStatus.DELIVERED;
import static cz.kramek.order.OrderStatus.EXPIRED;
import static cz.kramek.order.OrderStatus.PACKED;
import static cz.kramek.order.OrderStatus.PENDING_PAYMENT;
import static cz.kramek.order.OrderStatus.SHIPPED;

import java.util.ArrayList;
import java.util.List;

import cz.kramek.order.OrderView;
import cz.kramek.order.PaymentMethod;

/** What an admin can do to an order. The page draws exactly the buttons allowed() returns. */
public enum AdminAction {
    MARK_PAID, MARK_PACKED, MARK_SHIPPED, MARK_DELIVERED, CANCEL;

    public static List<AdminAction> allowed(OrderView o) {
        var actions = new ArrayList<AdminAction>();
        // Only transfers are confirmed by hand, also late ones; card payments are confirmed by GoPay alone.
        boolean unpaid = o.status() == PENDING_PAYMENT || o.status() == EXPIRED;
        if (unpaid && o.paymentMethod() == PaymentMethod.BANK_TRANSFER) actions.add(MARK_PAID);
        if (o.status().canMoveTo(PACKED)) actions.add(MARK_PACKED);
        if (o.status().canMoveTo(SHIPPED)) actions.add(MARK_SHIPPED);
        if (o.status().canMoveTo(DELIVERED)) actions.add(MARK_DELIVERED);
        if (o.status().canMoveTo(CANCELLED)) actions.add(CANCEL);
        return actions;
    }
}
