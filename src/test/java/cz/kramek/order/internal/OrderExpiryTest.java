package cz.kramek.order.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;

import cz.kramek.TestCatalog;
import cz.kramek.TestcontainersConfiguration;
import cz.kramek.cart.CartService;
import cz.kramek.checkout.CheckoutRequest;
import cz.kramek.checkout.CheckoutService;
import cz.kramek.order.PaymentMethod;
import cz.kramek.order.ShippingMethod;

// Same package as the package-private job, so the test can call it directly instead of waiting a minute.
@SpringBootTest
@AutoConfigureMockMvc          // one shared configuration = one app and one database for all tests
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("dev")          // same configuration as StockRaceTest, so the context is reused
class OrderExpiryTest {

    @Autowired OrderExpiryJob job;
    @Autowired CheckoutService checkout;
    @Autowired CartService carts;
    @Autowired JdbcClient jdbc;

    String placeOrder(long skuId, int qty) {
        UUID cart = carts.create();
        carts.setQuantity(cart, skuId, qty);
        return checkout.placeOrder(cart, new CheckoutRequest("expiry@example.cz", "+420777123456", "Exp", "Iry",
            ShippingMethod.PACKETA_HOME, null, null, "Letenská 1", "Praha", "11800", PaymentMethod.BANK_TRANSFER),
            UUID.randomUUID()).number();
    }

    String status(String number) {
        return jdbc.sql("select status from orders where number = ?").param(number).query(String.class).single();
    }

    @Test
    void overdueOrderExpiresRecordsWhyAndGivesStockBack() {
        long sku = TestCatalog.insertSku(jdbc, 10, 28900, 12);
        String number = placeOrder(sku, 3);
        assertThat(TestCatalog.reserved(jdbc, sku)).isEqualTo(3);

        jdbc.sql("update orders set reserved_until = now() - interval '1 minute' where number = ?").param(number).update();
        job.expireOverdueOrders();

        assertThat(status(number)).isEqualTo("EXPIRED");
        assertThat(TestCatalog.reserved(jdbc, sku)).isZero();
        assertThat(jdbc.sql("""
            select from_status || '>' || to_status || ':' || reason from order_status_history h
              join orders o on o.id = h.order_id
             where o.number = ? and h.to_status = 'EXPIRED'
            """).param(number).query(String.class).single())
            .isEqualTo("PENDING_PAYMENT>EXPIRED:reservation ran out");
        assertThat(jdbc.sql("""
            select count(*) from stock_reservation r join orders o on o.id = r.order_id
             where o.number = ? and r.released_at is not null
            """).param(number).query(Long.class).single()).isEqualTo(1);
    }

    @Test
    void orderStillWithinItsReservationIsLeftAlone() {
        long sku = TestCatalog.insertSku(jdbc, 10, 28900, 12);
        String number = placeOrder(sku, 2);

        job.expireOverdueOrders();

        assertThat(status(number)).isEqualTo("PENDING_PAYMENT");
        assertThat(TestCatalog.reserved(jdbc, sku)).isEqualTo(2);
    }
}
