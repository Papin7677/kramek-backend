package cz.kramek.admin;

import java.util.List;

import cz.kramek.order.OrderView;
import cz.kramek.order.StatusChange;
import cz.kramek.payment.PaymentView;
import cz.kramek.shipping.ShipmentView;

/** Everything the admin sees about one order. shipment is null until the order is packed. */
public record AdminOrder(OrderView order, List<VatRow> vat, List<PaymentView> payments, ShipmentView shipment,
                         List<StatusChange> history, List<AdminAction> allowedActions) {

    /** Goods and their share of shipping at one VAT rate. */
    public record VatRow(int rate, long grossHal, long vatHal) {}
}
