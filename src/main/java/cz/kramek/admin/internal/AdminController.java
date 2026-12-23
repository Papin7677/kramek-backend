package cz.kramek.admin.internal;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import cz.kramek.admin.AdminAction;
import cz.kramek.admin.AdminOrder;
import cz.kramek.catalog.StockService;
import cz.kramek.catalog.StockView;
import cz.kramek.notification.Outbox;
import cz.kramek.notification.OutboxEmail;
import cz.kramek.order.OrderService;
import cz.kramek.order.OrderStatus;
import cz.kramek.order.OrderSummary;
import cz.kramek.order.OrderView;
import cz.kramek.payment.PaymentService;
import cz.kramek.shared.PageView;
import cz.kramek.shared.Vat;
import cz.kramek.shipping.ShippingService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/** The back office. SecurityConfig lets both admin roles read and only ADMIN change anything. */
@RestController
@RequestMapping("/api/admin")
class AdminController {
    record Me(String email, boolean readOnly) {}
    record StockRequest(@Min(0) @Max(100_000) int stockOnHand) {}

    private static final int PAGE_SIZE = 20;

    private final OrderService orders;
    private final PaymentService payments;
    private final ShippingService shipping;
    private final StockService stock;
    private final Outbox outbox;

    AdminController(OrderService orders, PaymentService payments, ShippingService shipping, StockService stock, Outbox outbox) {
        this.orders = orders;
        this.payments = payments;
        this.shipping = shipping;
        this.stock = stock;
        this.outbox = outbox;
    }

    @GetMapping("/me")
    Me me(Authentication auth) { return new Me(auth.getName(), readOnly(auth)); }

    @GetMapping("/orders")
    PageView<OrderSummary> list(@RequestParam(required = false) OrderStatus status,
                                @RequestParam(defaultValue = "") String q,
                                @RequestParam(defaultValue = "0") int page, Authentication auth) {
        // Searching by email would let the masked login guess addresses letter by letter.
        String query = readOnly(auth) && !q.matches("\\d*") ? "\u0001" : q;      // matches nothing
        PageView<OrderSummary> found = orders.search(status, query, Math.max(0, page), PAGE_SIZE);
        if (!readOnly(auth)) return found;
        return new PageView<>(found.items().stream().map(Masking::summary).toList(), found.page(), found.size(), found.total());
    }

    @GetMapping("/orders/{number}")
    AdminOrder detail(@PathVariable String number, Authentication auth) {
        OrderView order = find(number);
        return new AdminOrder(readOnly(auth) ? Masking.order(order) : order, vat(order), payments.paymentsFor(number),
            shipping.shipmentFor(number).orElse(null), orders.history(number), AdminAction.allowed(order));
    }

    @PostMapping("/orders/{number}/actions/{action}")
    AdminOrder act(@PathVariable String number, @PathVariable AdminAction action, Authentication auth) {
        if (!AdminAction.allowed(find(number)).contains(action)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This action is no longer possible; the order has changed");
        }
        String who = "by " + auth.getName();
        switch (action) {
            case MARK_PAID -> orders.markPaid(number);
            case MARK_PACKED -> orders.advance(number, OrderStatus.PACKED, who);
            case MARK_SHIPPED -> orders.advance(number, OrderStatus.SHIPPED, who);
            case MARK_DELIVERED -> orders.advance(number, OrderStatus.DELIVERED, who);
            case CANCEL -> orders.cancel(number, who);
        }
        return detail(number, auth);
    }

    /** The parcel label. Only live Packeta makes one, so mock mode answers 404. */
    @GetMapping("/orders/{number}/label.pdf")
    ResponseEntity<byte[]> label(@PathVariable String number, Authentication auth) {
        if (readOnly(auth)) throw new ResponseStatusException(HttpStatus.FORBIDDEN);      // it prints the address
        byte[] pdf = shipping.label(number).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No label"));
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF).cacheControl(CacheControl.noStore()).body(pdf);
    }

    @GetMapping("/stock")
    List<StockView> stock() { return stock.overview(); }

    @PutMapping("/stock/{skuId}")
    List<StockView> setStock(@PathVariable long skuId, @Valid @RequestBody StockRequest body) {
        if (!stock.setOnHand(skuId, body.stockOnHand())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Customers have already reserved more than that");
        }
        return stock.overview();
    }

    @GetMapping("/outbox")
    List<OutboxEmail> outbox(Authentication auth) {
        List<OutboxEmail> emails = outbox.latest();
        return readOnly(auth) ? emails.stream().map(Masking::outbox).toList() : emails;
    }

    private OrderView find(String number) {
        return orders.findByNumber(number).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
    }

    private static boolean readOnly(Authentication auth) {
        return auth.getAuthorities().stream().noneMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
    }

    /** Totals per VAT rate, with shipping split the way checkout did it. */
    static List<AdminOrder.VatRow> vat(OrderView o) {
        Map<Integer, Long> goods = new TreeMap<>();
        Map<Integer, Long> vat = new TreeMap<>();
        for (OrderView.Line l : o.lines()) {
            goods.merge(l.vatRate(), l.lineGrossHal(), Long::sum);
            vat.merge(l.vatRate(), l.lineVatHal(), Long::sum);
        }
        Map<Integer, Long> shipping = o.shippingGrossHal() == 0 ? new LinkedHashMap<>() : Vat.allocate(o.shippingGrossHal(), goods);
        return goods.entrySet().stream().map(e -> {
            long share = shipping.getOrDefault(e.getKey(), 0L);
            return new AdminOrder.VatRow(e.getKey(), e.getValue() + share, vat.get(e.getKey()) + Vat.fromGross(share, e.getKey()));
        }).toList();
    }
}
