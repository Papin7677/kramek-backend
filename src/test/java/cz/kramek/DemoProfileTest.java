package cz.kramek;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;

import org.awaitility.Awaitility;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import cz.kramek.cart.CartService;
import cz.kramek.checkout.CheckoutService;
import cz.kramek.notification.Mailer;
import cz.kramek.notification.Outbox;
import cz.kramek.order.PaymentMethod;
import cz.kramek.payment.PaymentService;

/** The profile the public demo runs with. */
@SpringBootTest(properties = "KRAMEK_DEMO_ADMIN_PASSWORD=only-for-this-test")
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("demo")
class DemoProfileTest {
    @Autowired CheckoutService checkout;
    @Autowired CartService carts;
    @Autowired PaymentService payments;
    @Autowired JdbcClient jdbc;
    @Autowired Outbox outbox;
    @Autowired DemoReset reset;
    @Autowired MockMvcTester mvc;
    @Autowired java.util.Map<String, Mailer> mailers;

    @Test
    void emailsAreStoredInsteadOfSent() {
        assertThat(mailers).containsKey("outboxMailer").doesNotContainKey("smtpMailer");
        mailers.get("outboxMailer").send("a@b.cz", "Zkouška", "<p>ahoj</p>");
        Awaitility.await().atMost(Duration.ofSeconds(5)).until(() ->
            outbox.latest().stream().anyMatch(e -> e.subject().equals("Zkouška")));
    }

    @Test
    void healthyWithoutAMailServer() {
        assertThat(mvc.get().uri("/actuator/health")).hasStatusOk();
    }

    @Test
    void apiDocsAreOff() {
        assertThat(mvc.get().uri("/v3/api-docs")).hasStatus4xxClientError();
    }

    @Test
    void nightlyResetForgetsOldOrdersAndRefillsShelves() {
        long sku = TestCatalog.insertSku(jdbc, 1, 28900, 12);
        String old = TestOrders.place(carts, checkout, sku, 1, PaymentMethod.BANK_TRANSFER).number();
        payments.start(old);
        jdbc.sql("update orders set created_at = now() - interval '8 days' where number = ?").param(old).update();
        jdbc.sql("update sku set stock_reserved = 0 where id = ?").param(sku).update();       // it expired long ago
        String recent = TestOrders.place(carts, checkout, sku, 1, PaymentMethod.BANK_TRANSFER).number();

        reset.nightlyReset();

        assertThat(jdbc.sql("select number from orders where number in (?, ?)").params(old, recent).query(String.class).list())
            .containsExactly(recent);
        assertThat(jdbc.sql("select stock_on_hand from sku where id = ?").param(sku).query(Integer.class).single()).isEqualTo(11);
    }
}
