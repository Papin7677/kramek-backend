package cz.kramek.order;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Everything needed to place an order: customer, delivery, payment and the priced lines.
 * Built by the checkout module, which owns the request format; the order module never sees it.
 */
public record NewOrder(String email, String phone, String firstName, String lastName,
                       ShippingMethod shippingMethod, String packetaPointId, String packetaPointName,
                       String street, String city, String zip, PaymentMethod paymentMethod,
                       List<NewOrderLine> lines, long itemsGrossHal, long shippingGrossHal, long totalVatHal) {

    public Map<Long, Integer> quantityBySku() {
        return lines.stream().collect(Collectors.toMap(NewOrderLine::skuId, NewOrderLine::quantity, Integer::sum));
    }
}
