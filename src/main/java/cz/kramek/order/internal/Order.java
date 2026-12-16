package cz.kramek.order.internal;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.AbstractAggregateRoot;

import cz.kramek.order.NewOrder;
import cz.kramek.order.NewOrderLine;
import cz.kramek.order.OrderCancelled;
import cz.kramek.order.OrderExpired;
import cz.kramek.order.OrderPacked;
import cz.kramek.order.OrderPaid;
import cz.kramek.order.OrderPlaced;
import cz.kramek.order.OrderShipped;
import cz.kramek.order.OrderStatus;
import cz.kramek.order.PaymentMethod;
import cz.kramek.order.ShippingMethod;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/**
 * An order and its lines and history. State changes go through {@link #moveTo}, which refuses
 * forbidden moves, records history and registers an event that Spring Data publishes on save.
 */
@Entity
@Table(name = "orders")                // "order" is a reserved word in SQL
public class Order extends AbstractAggregateRoot<Order> {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String number;
    private UUID publicToken;
    private UUID checkoutKey;
    @Enumerated(EnumType.STRING)
    private OrderStatus status;
    private String email;
    private String phone;
    private String firstName;
    private String lastName;
    @Enumerated(EnumType.STRING)
    private ShippingMethod shippingMethod;
    private String packetaPointId;
    private String packetaPointName;
    private String street;
    private String city;
    private String zip;
    @Enumerated(EnumType.STRING)
    private PaymentMethod paymentMethod;
    private long itemsGrossHal;
    private long shippingGrossHal;
    private long totalGrossHal;
    private long totalVatHal;
    private String currency;
    private Instant reservedUntil;
    private Instant createdAt;
    private Instant paidAt;
    @Version
    private int version;              // two concurrent updates: one wins, the other fails cleanly

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL)
    @OrderBy("id")
    private List<OrderLine> lines = new ArrayList<>();

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL)
    @OrderBy("id")
    private List<OrderStatusChange> history = new ArrayList<>();

    protected Order() {}

    /** A new order in PENDING_PAYMENT with its lines, a first history row and an OrderPlaced event. */
    public static Order place(String number, UUID checkoutKey, NewOrder n, Instant reservedUntil) {
        Order o = new Order();
        o.number = number;
        o.publicToken = UUID.randomUUID();
        o.checkoutKey = checkoutKey;
        o.email = n.email();
        o.phone = n.phone();
        o.firstName = n.firstName();
        o.lastName = n.lastName();
        o.shippingMethod = n.shippingMethod();
        o.packetaPointId = n.packetaPointId();
        o.packetaPointName = n.packetaPointName();
        o.street = n.street();
        o.city = n.city();
        o.zip = n.zip();
        o.paymentMethod = n.paymentMethod();
        o.itemsGrossHal = n.itemsGrossHal();
        o.shippingGrossHal = n.shippingGrossHal();
        o.totalGrossHal = Math.addExact(n.itemsGrossHal(), n.shippingGrossHal());
        o.totalVatHal = n.totalVatHal();
        // Hibernate inserts every mapped field, so SQL column defaults never apply: set them here.
        o.currency = "CZK";
        o.createdAt = Instant.now();
        o.reservedUntil = reservedUntil;
        for (NewOrderLine l : n.lines()) {
            o.lines.add(new OrderLine(o, l));
        }
        o.status = OrderStatus.PENDING_PAYMENT;
        o.history.add(new OrderStatusChange(o, null, OrderStatus.PENDING_PAYMENT, "order placed"));
        o.registerEvent(new OrderPlaced(number));
        return o;
    }

    public void moveTo(OrderStatus next, String reason) {
        if (!status.canMoveTo(next)) {
            throw new IllegalStateException("Order " + number + " can't go from " + status + " to " + next);
        }
        history.add(new OrderStatusChange(this, status, next, reason));
        status = next;
        switch (next) {
            case PAID -> { paidAt = Instant.now(); registerEvent(new OrderPaid(number)); }
            case PACKED -> registerEvent(new OrderPacked(number));
            case SHIPPED -> registerEvent(new OrderShipped(number));
            case EXPIRED -> registerEvent(new OrderExpired(number));
            case CANCELLED -> registerEvent(new OrderCancelled(number, paidAt != null));
            default -> {}
        }
    }

    public Long getId() { return id; }
    public String getNumber() { return number; }
    public UUID getPublicToken() { return publicToken; }
    public UUID getCheckoutKey() { return checkoutKey; }
    public OrderStatus getStatus() { return status; }
    public String getEmail() { return email; }
    public String getPhone() { return phone; }
    public String getFirstName() { return firstName; }
    public String getLastName() { return lastName; }
    public ShippingMethod getShippingMethod() { return shippingMethod; }
    public String getPacketaPointId() { return packetaPointId; }
    public String getPacketaPointName() { return packetaPointName; }
    public String getStreet() { return street; }
    public String getCity() { return city; }
    public String getZip() { return zip; }
    public PaymentMethod getPaymentMethod() { return paymentMethod; }
    public long getItemsGrossHal() { return itemsGrossHal; }
    public long getShippingGrossHal() { return shippingGrossHal; }
    public long getTotalGrossHal() { return totalGrossHal; }
    public long getTotalVatHal() { return totalVatHal; }
    public String getCurrency() { return currency; }
    public Instant getReservedUntil() { return reservedUntil; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getPaidAt() { return paidAt; }
    public List<OrderLine> getLines() { return lines; }
    public List<OrderStatusChange> getHistory() { return history; }
}
