package cz.kramek.checkout;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;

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
import cz.kramek.catalog.OutOfStockException;
import cz.kramek.order.PaymentMethod;
import cz.kramek.order.ShippingMethod;

@SpringBootTest
@AutoConfigureMockMvc          // one shared configuration = one app and one database for all tests
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("dev")
class StockRaceTest {                         // no @Transactional here, on purpose: it would serialise the race

    @Autowired CheckoutService checkout;
    @Autowired CartService carts;
    @Autowired JdbcClient jdbc;

    @Test
    void twentyBuyersForFiveBagsGiveExactlyFiveOrders() throws Exception {
        long skuId = TestCatalog.insertSku(jdbc, 5, 10000, 12);
        List<UUID> cartIds = IntStream.range(0, 20).mapToObj(i -> {
            UUID cart = carts.create();
            carts.setQuantity(cart, skuId, 1);
            return cart;
        }).toList();

        var start = new CountDownLatch(1);
        var results = new ArrayList<Future<Boolean>>();
        try (var pool = Executors.newFixedThreadPool(20)) {
            for (UUID cart : cartIds) {
                results.add(pool.submit(() -> {
                    start.await();                      // everyone starts at the same moment
                    try {
                        checkout.placeOrder(cart, sampleRequest(), UUID.randomUUID());
                        return true;
                    } catch (OutOfStockException e) {
                        return false;
                    }
                }));
            }
            start.countDown();
        }                                               // closing the pool waits for all tasks

        long succeeded = results.stream().filter(Future::resultNow).count();
        assertThat(succeeded).isEqualTo(5);
        assertThat(TestCatalog.reserved(jdbc, skuId)).isEqualTo(5);
    }

    private CheckoutRequest sampleRequest() {
        return new CheckoutRequest("race@example.cz", "+420777123456", "Race", "Test",
            ShippingMethod.PACKETA_HOME, null, null, "Letenská 1", "Praha", "11800", PaymentMethod.BANK_TRANSFER);
    }
}
