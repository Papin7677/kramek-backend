package cz.kramek.order;

import java.time.Duration;
import java.time.Instant;
import java.time.Year;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import cz.kramek.KramekProperties;
import cz.kramek.catalog.OutOfStockException;
import cz.kramek.catalog.StockService;
import cz.kramek.order.internal.Order;
import cz.kramek.order.internal.OrderLine;
import cz.kramek.order.internal.OrderRepository;
import cz.kramek.order.internal.OrderSearch;
import cz.kramek.order.internal.StockReservation;
import cz.kramek.order.internal.StockReservationRepository;
import cz.kramek.shared.PageView;

@Service
public class OrderService {
    private static final ZoneId PRAGUE = ZoneId.of("Europe/Prague");

    private final OrderRepository orders;
    private final StockReservationRepository reservations;
    private final StockService stock;
    private final KramekProperties props;
    private final OrderSearch search;

    OrderService(OrderRepository orders, StockReservationRepository reservations, StockService stock,
                 KramekProperties props, OrderSearch search) {
        this.orders = orders;
        this.reservations = reservations;
        this.stock = stock;
        this.props = props;
        this.search = search;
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

    /**
     * Money arrived. A pending order uses up its reserved stock. An expired one tries to get its stock
     * back first; if that is gone, or the order was cancelled, CannotFulfilException tells the caller
     * to refund. An order that is already paid stays as it is.
     */
    @Transactional
    public void markPaid(String number) {
        Order order = orders.findByNumber(number).orElseThrow();
        switch (order.getStatus()) {
            case PENDING_PAYMENT -> {
                List<StockReservation> open = reservations.findOpenByOrderId(order.getId());
                open.forEach(StockReservation::markConsumed);
                order.moveTo(OrderStatus.PAID, "payment received");
                orders.save(order);
                open.forEach(r -> stock.consume(r.getSkuId(), r.getQuantity()));      // stock SQL last, see expire()
            }
            case EXPIRED -> {
                Map<Long, Integer> quantities = quantities(order);
                List<StockReservation> again = StockReservation.forOrder(order, quantities);
                again.forEach(StockReservation::markConsumed);
                reservations.saveAll(again);
                order.moveTo(OrderStatus.PAID, "late payment");
                orders.save(order);
                try {
                    stock.reserve(quantities);
                } catch (OutOfStockException e) {
                    throw new CannotFulfilException(number, "paid late, stock is gone");
                }
                quantities.forEach(stock::consume);
            }
            case CANCELLED -> throw new CannotFulfilException(number, "it was cancelled");
            default -> { }                                                            // already paid or further along
        }
    }

    /** Moves a paid order along: PACKED, SHIPPED or DELIVERED. */
    @Transactional
    public void advance(String number, OrderStatus next, String reason) {
        if (next != OrderStatus.PACKED && next != OrderStatus.SHIPPED && next != OrderStatus.DELIVERED) {
            throw new IllegalArgumentException(next + " has its own method");
        }
        Order order = orders.findByNumber(number).orElseThrow();
        order.moveTo(next, reason);
        orders.save(order);
    }

    /** Cancels an order. Unpaid: its reservations are released. Paid: the goods go back on the shelf. */
    @Transactional
    public void cancel(String number, String reason) {
        Order order = orders.findByNumber(number).orElseThrow();
        boolean wasPaid = order.getStatus() == OrderStatus.PAID;
        List<StockReservation> open = reservations.findOpenByOrderId(order.getId());
        Map<Long, Integer> sold = wasPaid ? quantities(order) : Map.of();
        open.forEach(StockReservation::markReleased);
        order.moveTo(OrderStatus.CANCELLED, reason);
        orders.save(order);
        open.forEach(r -> stock.release(r.getSkuId(), r.getQuantity()));
        sold.forEach(stock::restock);
    }

    /** Quantities by SKU in ascending id order, the order every stock change locks rows in. */
    private static Map<Long, Integer> quantities(Order order) {
        return order.getLines().stream().collect(
            Collectors.toMap(OrderLine::getSkuId, OrderLine::getQuantity, Integer::sum, TreeMap::new));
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

    /** One page of orders, newest first. query matches part of the order number or the email. */
    @Transactional(readOnly = true)
    public PageView<OrderSummary> search(OrderStatus status, String query, int page, int size) {
        return search.find(status, query, page, size);
    }

    @Transactional(readOnly = true)
    public List<StatusChange> history(String number) {
        return orders.findByNumber(number).orElseThrow().getHistory().stream()
            .map(h -> new StatusChange(h.getFromStatus(), h.getToStatus(), h.getReason(), h.getChangedAt())).toList();
    }

    private static OrderView toView(Order o) {
        return new OrderView(o.getNumber(), o.getPublicToken(), o.getStatus(), o.getEmail(), o.getPhone(),
            o.getFirstName(), o.getLastName(), o.getShippingMethod(), o.getPacketaPointId(), o.getPacketaPointName(),
            o.getStreet(), o.getCity(), o.getZip(), o.getPaymentMethod(), o.getItemsGrossHal(), o.getShippingGrossHal(),
            o.getTotalGrossHal(), o.getTotalVatHal(), o.getReservedUntil(), o.getCreatedAt(), o.getPaidAt(),
            o.getLines().stream().map(l -> new OrderView.Line(l.getSkuId(), l.getSkuCode(), l.getName(),
                l.getUnitPriceGrossHal(), l.getQuantity(), l.getVatRate(), l.getLineGrossHal(), l.getLineVatHal(),
                l.getWeightGrams())).toList());
    }

    private static PlacedOrder toPlaced(Order o) {
        return new PlacedOrder(o.getNumber(), o.getPublicToken(), o.getPaymentMethod());
    }
}
