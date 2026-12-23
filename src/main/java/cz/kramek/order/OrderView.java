package cz.kramek.order;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** The order as other modules may see it: a plain snapshot, never the entity. Amounts in haléře. */
public record OrderView(String number, UUID token, OrderStatus status, String email, String phone,
                        String firstName, String lastName, ShippingMethod shippingMethod,
                        String packetaPointId, String packetaPointName, String street, String city, String zip,
                        PaymentMethod paymentMethod, long itemsGrossHal, long shippingGrossHal,
                        long totalGrossHal, long totalVatHal, Instant reservedUntil, Instant createdAt,
                        Instant paidAt, List<Line> lines) {

    public record Line(long skuId, String skuCode, String name, long unitPriceGrossHal, int quantity,
                       int vatRate, long lineGrossHal, long lineVatHal, int weightGrams) {}
}
