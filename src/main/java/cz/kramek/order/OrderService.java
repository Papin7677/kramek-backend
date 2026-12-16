package cz.kramek.order;

import java.time.Duration;
import java.time.Instant;
import java.time.Year;
import java.time.ZoneId;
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

    @Transactional(readOnly = true)
    public Optional<PlacedOrder> findByCheckoutKey(UUID checkoutKey) {
        return orders.findByCheckoutKey(checkoutKey).map(OrderService::toPlaced);
    }

    private static PlacedOrder toPlaced(Order o) {
        return new PlacedOrder(o.getNumber(), o.getPublicToken(), o.getPaymentMethod());
    }
}
