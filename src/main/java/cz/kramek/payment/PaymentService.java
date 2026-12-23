package cz.kramek.payment;

import java.util.List;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

import cz.kramek.KramekProperties;
import cz.kramek.order.CannotFulfilException;
import cz.kramek.order.OrderCancelled;
import cz.kramek.order.OrderPaid;
import cz.kramek.order.OrderService;
import cz.kramek.order.OrderStatus;
import cz.kramek.order.OrderView;
import cz.kramek.order.PaymentMethod;
import cz.kramek.payment.internal.CreatePayment;
import cz.kramek.payment.internal.GoPayClient;
import cz.kramek.payment.internal.GoPayPayment;
import cz.kramek.payment.internal.GoPayProperties;
import cz.kramek.payment.internal.PaymentStore;
import cz.kramek.payment.internal.PaymentStore.Stored;
import tools.jackson.databind.json.JsonMapper;

/**
 * Bank transfers and GoPay card payments. An order becomes paid only on a state this server read
 * from GoPay itself; notifications and customer redirects merely trigger that check.
 */
@Service
public class PaymentService {
    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);
    private static final String PAID = "PAID";
    private static final String REFUNDED = "REFUNDED";

    private final OrderService orders;
    private final PaymentStore store;
    private final GoPayClient gopay;
    private final GoPayProperties gopayProps;
    private final KramekProperties kramek;
    private final JsonMapper json;
    private final TransactionOperations tx;

    PaymentService(OrderService orders, PaymentStore store, GoPayClient gopay, GoPayProperties gopayProps,
                   KramekProperties kramek, JsonMapper json, TransactionOperations tx) {
        this.orders = orders;
        this.store = store;
        this.gopay = gopay;
        this.gopayProps = gopayProps;
        this.kramek = kramek;
        this.json = json;
        this.tx = tx;
    }

    /**
     * Starts the payment of a freshly placed order and returns the gateway URL for card orders.
     * Safe to repeat: a retried checkout gets the payment that already exists. Empty when GoPay
     * is down; the order still stands and its page offers to pay again.
     */
    public Optional<String> start(String orderNumber) {
        OrderView order = orders.findByNumber(orderNumber).orElseThrow();
        if (order.paymentMethod() == PaymentMethod.BANK_TRANSFER) {
            store.recordTransfer(order.number(), order.totalGrossHal());
            return Optional.empty();
        }
        Optional<Stored> existing = store.latestGoPay(orderNumber);
        return existing.isPresent() ? existing.map(Stored::gatewayUrl) : createCardPayment(order);
    }

    public Optional<String> payAgain(OrderView order) {
        return createCardPayment(order);
    }

    private Optional<String> createCardPayment(OrderView order) {
        String base = kramek.publicBaseUrl().toString();
        var request = new CreatePayment(
            new CreatePayment.Payer(new CreatePayment.Contact(order.email())),
            new CreatePayment.Target("ACCOUNT", gopayProps.goid()),
            order.totalGrossHal(), "CZK", order.number(), "Krámek objednávka " + order.number(),
            new CreatePayment.Callback(base + "/objednavka/" + order.token(), base + "/api/payments/gopay/notify"),
            "CS");
        try {
            GoPayPayment created = gopay.create(request);
            store.recordGoPay(order.number(), created, order.totalGrossHal());
            return Optional.of(created.gwUrl());
        } catch (RestClientException e) {
            log.warn("GoPay create failed for order {}: {}", order.number(), e.getMessage());
            return Optional.empty();
        }
    }

    /** Asks GoPay about an unpaid card order while its page is open. A GoPay outage must not break the page. */
    public void refresh(OrderView order) {
        if (order.paymentMethod() != PaymentMethod.CARD || order.status() != OrderStatus.PENDING_PAYMENT) return;
        store.latestGoPay(order.number()).filter(p -> store.mayCheck(p.id())).ifPresent(p -> {
            try {
                syncFromGoPay(Long.parseLong(p.providerPaymentId()));
            } catch (RuntimeException e) {
                log.info("Could not refresh payment of order {}: {}", order.number(), e.getMessage());
            }
        });
    }

    /**
     * Reads the payment's real state from GoPay and applies it once, however often it is called.
     * Any failure surfaces as an error response, so GoPay sends the notification again.
     */
    public void syncFromGoPay(long goPayId) {
        Stored payment = store.find(goPayId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Unknown payment"));
        GoPayPayment remote = gopay.status(goPayId);                      // outside any transaction: no locks held
        store.recordEvent(payment.id(), remote.state(), json.writeValueAsString(remote));
        try {
            tx.executeWithoutResult(s -> apply(goPayId, remote.state()));
        } catch (CannotFulfilException e) {
            // The transaction above rolled back completely; the refund is a step of its own.
            log.info("Refunding: {}", e.getMessage());
            refund(goPayId);
        }
    }

    /** Every payment of an order with the provider's answers, for the admin. */
    public List<PaymentView> paymentsFor(String orderNumber) {
        return store.viewsFor(orderNumber);
    }

    private void apply(long goPayId, String remoteState) {
        Stored payment = store.lock(goPayId);
        if (payment.state().equals(remoteState) || payment.state().equals(REFUNDED)) return;   // duplicate
        if (payment.state().equals(PAID) && !remoteState.endsWith(REFUNDED)) return;           // an older answer arrived late
        if (remoteState.equals(PAID)) {
            if (!store.paidGoPay(payment.orderNumber()).isEmpty()) {
                throw new CannotFulfilException(payment.orderNumber(), "it was already paid by another card payment");
            }
            orders.markPaid(payment.orderNumber());
        }
        store.setState(payment.id(), remoteState);
    }

    /** Holds the row lock during the call, so two notifications can never refund twice. */
    private void refund(long goPayId) {
        tx.executeWithoutResult(s -> {
            Stored payment = store.lock(goPayId);
            if (payment.state().equals(REFUNDED)) return;
            gopay.refund(goPayId, payment.amountHal());
            store.setState(payment.id(), REFUNDED);
        });
    }

    @ApplicationModuleListener
    void on(OrderPaid event) {
        store.setTransferState(event.number(), PAID);         // no-op for card orders
    }

    /** Card payments are refunded automatically; a bank transfer is flagged for a person to send back. */
    @ApplicationModuleListener
    void on(OrderCancelled event) {
        if (!event.wasPaid()) return;
        store.setTransferState(event.number(), "REFUND_DUE");
        store.paidGoPay(event.number()).forEach(p -> refund(Long.parseLong(p.providerPaymentId())));
    }
}
