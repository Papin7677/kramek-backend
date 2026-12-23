package cz.kramek.payment.internal;

import java.util.UUID;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import cz.kramek.order.OrderService;
import cz.kramek.order.OrderStatus;
import cz.kramek.order.OrderView;
import cz.kramek.order.PaymentMethod;
import cz.kramek.payment.BankProperties;
import cz.kramek.payment.CustomerOrder;
import cz.kramek.payment.Spayd;

/** The customer's order page. Orders are found by their random token, never by the guessable number. */
@RestController
@RequestMapping("/api/orders/by-token/{token}")
class CustomerOrderController {
    private final OrderService orders;
    private final BankProperties bank;

    CustomerOrderController(OrderService orders, BankProperties bank) {
        this.orders = orders;
        this.bank = bank;
    }

    @GetMapping
    ResponseEntity<CustomerOrder> order(@PathVariable UUID token) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(view(find(token)));
    }

    /** Exists only while a bank transfer is awaited; never cached, because it holds payment details. */
    @GetMapping(value = "/qr.svg", produces = "image/svg+xml")
    ResponseEntity<String> qr(@PathVariable UUID token) {
        OrderView order = find(token);
        if (!awaitsTransfer(order)) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        String spayd = Spayd.forPayment(bank.iban(), order.totalGrossHal(), order.number(), bank.payeeName(),
            "Objednávka " + order.number());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(QrSvg.render(spayd));
    }

    private OrderView find(UUID token) {
        return orders.findByToken(token)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
    }

    private CustomerOrder view(OrderView order) {
        var transfer = awaitsTransfer(order)
            ? new CustomerOrder.BankTransfer(bank.accountNumber(), order.totalGrossHal(), order.number()) : null;
        boolean canPay = order.paymentMethod() == PaymentMethod.CARD && order.status() == OrderStatus.PENDING_PAYMENT;
        return new CustomerOrder(order, transfer, canPay);
    }

    private static boolean awaitsTransfer(OrderView order) {
        return order.paymentMethod() == PaymentMethod.BANK_TRANSFER && order.status() == OrderStatus.PENDING_PAYMENT;
    }
}
