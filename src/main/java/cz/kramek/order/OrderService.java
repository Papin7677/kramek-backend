package cz.kramek.order;

import java.time.Duration;
import java.time.Instant;
import java.time.Year;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import cz.kramek.KramekProperties;
import cz.kramek.catalog.StockService;
import cz.kramek.order.internal.Order;
import cz.kramek.order.internal.OrderRepository;
import cz.kramek.order.internal.StockReservation;
import cz.kramek.order.internal.StockReservationRepository;

@Service
public class OrderService {
    private static final ZoneId PRAGUE = ZoneId.of("Europe/Prague");

    private final OrderRepository orders;
    private final StockReservationRepository reservations;
    private final StockService stock;
    private final KramekProperties props;

    OrderService(OrderRepository orders, StockReservationRepository reservations, StockService stock,
                 KramekProperties props) {
        this.orders = orders;
        this.reservations = reservations;
        this.stock = stock;
        this.props = props;
    }

    /**
     * Creates the order, reserves its stock and records the reservations in ONE transaction.
     * A repeat with the same checkout key returns the existing order instead of placing a second one.
     */
    @Transactional
    public PlacedOrder place(UUID checkoutKey, NewOrder newOrder) {
        var existing = orders.findByCheckoutKey(checkoutKey);
        if (existing.isPresent()) return toPlaced(existing.get());      // a retry: same order back

        long seq = orders.nextOrderSequence();
        String number = "%d%06d".formatted(Year.now(PRAGUE).getValue(), seq);
        Duration hold = newOrder.paymentMethod() == PaymentMethod.CARD
            ? props.reservation().card() : props.reservation().bankTransfer();

        Order order = Order.place(number, checkoutKey, newOrder, Instant.now().plus(hold));
        orders.save(order);                                   // first, so reservations have an order to point to
        reservations.saveAll(StockReservation.forOrder(order, newOrder.quantityBySku()));
        // Stock SQL last: its update flushes the entities above, then clears Hibernate's session.
        stock.reserve(newOrder.quantityBySku());              // short stock throws -> everything rolls back
        return toPlaced(order);
    }

    /**
     * Expires one overdue unpaid order and gives its stock back, in its own transaction.
     * Does nothing if the order was paid or its reservation extended in the meantime.
     */
    @Transactional
    public void expire(long orderId) {
        Order order = orders.findById(orderId).orElseThrow();
        if (order.getStatus() != OrderStatus.PENDING_PAYMENT || order.getReservedUntil().isAfter(Instant.now())) {
            return;
        }
        order.moveTo(OrderStatus.EXPIRED, "reservation ran out");
        List<StockReservation> open = reservations.findOpenByOrderId(orderId);
        open.forEach(StockReservation::markReleased);
        orders.save(order);                                   // publishes OrderExpired; @Version guards a racing payment
        // Entity changes first, stock SQL last. The SQL update flushes pending changes, then clears
        // Hibernate's session: anything changed after the first release would be detached and lost.
        for (StockReservation r : open) {
            stock.release(r.getSkuId(), r.getQuantity());
        }
    }

    @Transactional(readOnly = true)
    public Optional<PlacedOrder> findByCheckoutKey(UUID checkoutKey) {
        return orders.findByCheckoutKey(checkoutKey).map(OrderService::toPlaced);
    }

    @Transactional(readOnly = true)
    public Optional<OrderView> findByNumber(String number) {
        return orders.findByNumber(number).map(OrderService::toView);
    }

    @Transactional(readOnly = true)
    public Optional<OrderView> findByToken(UUID token) {
        return orders.findByPublicToken(token).map(OrderService::toView);
    }

    private static OrderView toView(Order o) {
        return new OrderView(o.getNumber(), o.getPublicToken(), o.getStatus(), o.getEmail(), o.getPhone(),
            o.getFirstName(), o.getLastName(), o.getShippingMethod(), o.getPacketaPointId(), o.getPacketaPointName(),
            o.getStreet(), o.getCity(), o.getZip(), o.getPaymentMethod(), o.getItemsGrossHal(), o.getShippingGrossHal(),
            o.getTotalGrossHal(), o.getTotalVatHal(), o.getReservedUntil(), o.getCreatedAt(), o.getPaidAt(),
            o.getLines().stream().map(l -> new OrderView.Line(l.getSkuId(), l.getSkuCode(), l.getName(),
                l.getUnitPriceGrossHal(), l.getQuantity(), l.getVatRate(), l.getLineGrossHal(), l.getLineVatHal())).toList());
    }

    private static PlacedOrder toPlaced(Order o) {
        return new PlacedOrder(o.getNumber(), o.getPublicToken(), o.getPaymentMethod());
    }
}
