package cz.kramek.payment;

import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import cz.kramek.order.OrderService;
import cz.kramek.order.OrderView;
import cz.kramek.order.PaymentMethod;

@Service
public class PaymentService {
    private final OrderService orders;
    private final JdbcClient jdbc;

    PaymentService(OrderService orders, JdbcClient jdbc) {
        this.orders = orders;
        this.jdbc = jdbc;
    }

    /** Starts the payment of a freshly placed order. Returns a gateway URL when the customer must go to one. */
    public Optional<String> start(String orderNumber) {
        OrderView order = orders.findByNumber(orderNumber).orElseThrow();
        if (order.paymentMethod() == PaymentMethod.BANK_TRANSFER) {
            jdbc.sql("""
                insert into payment (order_number, provider, state, amount_hal)
                values (?, 'BANK_TRANSFER', 'WAITING', ?)
                on conflict (order_number) where provider = 'BANK_TRANSFER' do nothing
                """).params(order.number(), order.totalGrossHal()).update();
        }
        return Optional.empty();
    }
}
