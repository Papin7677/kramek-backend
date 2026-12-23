package cz.kramek.payment;

import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.serverError;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;

import org.awaitility.Awaitility;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import com.github.tomakehurst.wiremock.WireMockServer;

import cz.kramek.TestCatalog;
import cz.kramek.TestOrders;
import cz.kramek.TestcontainersConfiguration;
import cz.kramek.cart.CartService;
import cz.kramek.checkout.CheckoutService;
import cz.kramek.order.OrderService;
import cz.kramek.order.PaymentMethod;
import cz.kramek.order.PlacedOrder;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("dev")
class GoPayFlowTest {
    private static final AtomicLong IDS = new AtomicLong(3_000_000_000L);      // provider ids are unique in the table

    @Autowired WireMockServer gopay;
    @Autowired MockMvcTester mvc;
    @Autowired CheckoutService checkout;
    @Autowired CartService carts;
    @Autowired OrderService orders;
    @Autowired PaymentService payments;
    @Autowired JdbcClient jdbc;

    long sku;

    @BeforeEach
    void freshStubs() {
        gopay.resetAll();
        gopay.stubFor(post("/api/oauth2/token").willReturn(okJson("""
            {"access_token":"test-token","token_type":"bearer","expires_in":1800}""")));
        sku = TestCatalog.insertSku(jdbc, 5, 28900, 12);
    }

    PlacedOrder order() { return TestOrders.place(carts, checkout, sku, 1, PaymentMethod.CARD); }

    static String body(long id, String state) {
        return """
            {"id":%d,"state":"%s","amount":40800,"currency":"CZK","gw_url":"https://example.test/gw/%d"}""".formatted(id, state, id);
    }

    long stubCreate() {
        long id = IDS.incrementAndGet();
        gopay.stubFor(post("/api/payments/payment").willReturn(okJson(body(id, "CREATED"))));
        return id;
    }

    void stubStatus(long id, String state) {
        gopay.stubFor(get("/api/payments/payment/" + id).willReturn(okJson(body(id, state))));
    }

    void stubRefund(long id) {
        gopay.stubFor(post("/api/payments/payment/" + id + "/refund").willReturn(okJson("{\"result\":\"FINISHED\"}")));
    }

    void notifyPaid(long id, HttpStatus expected) {
        assertThat(mvc.get().uri("/api/payments/gopay/notify?id=" + id)).hasStatus(expected);
    }

    String status(PlacedOrder o) {
        return jdbc.sql("select status from orders where number = ?").param(o.number()).query(String.class).single();
    }

    String paymentState(long id) {
        return jdbc.sql("select state from payment where provider_payment_id = ?").param("" + id).query(String.class).single();
    }

    int onHand() {
        return jdbc.sql("select stock_on_hand from sku where id = ?").param(sku).query(Integer.class).single();
    }

    void refundedExactlyOnce(long id) {
        gopay.verify(1, postRequestedFor(urlEqualTo("/api/payments/payment/" + id + "/refund")));
    }

    @Test
    void duplicatePaidNotificationPaysTheOrderOnce() {
        long id = stubCreate();
        PlacedOrder o = order();
        assertThat(payments.start(o.number())).contains("https://example.test/gw/" + id);
        assertThat(payments.start(o.number())).contains("https://example.test/gw/" + id);   // a retried checkout
        gopay.verify(1, postRequestedFor(urlEqualTo("/api/payments/payment")));
        stubStatus(id, "PAID");

        notifyPaid(id, HttpStatus.OK);
        notifyPaid(id, HttpStatus.OK);

        assertThat(status(o)).isEqualTo("PAID");
        assertThat(jdbc.sql("""
            select count(*) from order_status_history where to_status = 'PAID'
               and order_id = (select id from orders where number = ?)""").param(o.number()).query(Long.class).single()).isEqualTo(1);
        assertThat(onHand()).isEqualTo(4);
        assertThat(TestCatalog.reserved(jdbc, sku)).isZero();
        assertThat(jdbc.sql("select count(*) from payment_event e join payment p on p.id = e.payment_id where p.provider_payment_id = ?")
            .param("" + id).query(Long.class).single()).isEqualTo(2);        // both answers are kept
    }

    @Test
    void gatewayErrorKeepsTheOrderAndOffersToPayAgain() {
        gopay.stubFor(post("/api/payments/payment").willReturn(serverError()));
        PlacedOrder o = order();
        assertThat(payments.start(o.number())).isEmpty();
        assertThat(status(o)).isEqualTo("PENDING_PAYMENT");
        assertThat(mvc.post().uri("/api/orders/by-token/{t}/pay", o.token()).with(csrf())).hasStatus(HttpStatus.SERVICE_UNAVAILABLE);

        long id = stubCreate();                                               // GoPay is back
        assertThat(mvc.post().uri("/api/orders/by-token/{t}/pay", o.token()).with(csrf()))
            .hasStatusOk().bodyJson().extractingPath("$.gatewayUrl").isEqualTo("https://example.test/gw/" + id);
    }

    @Test
    void slowGatewayDoesNotHoldTheCustomer() {
        gopay.stubFor(post("/api/payments/payment").willReturn(okJson(body(1, "CREATED")).withFixedDelay(3000)));
        PlacedOrder o = order();
        long before = System.nanoTime();
        assertThat(payments.start(o.number())).isEmpty();
        assertThat(Duration.ofNanos(System.nanoTime() - before)).isLessThan(Duration.ofMillis(2500));
        assertThat(status(o)).isEqualTo("PENDING_PAYMENT");
    }

    @Test
    void latePaymentStillGetsTheGoodsWhenStockIsFree() {
        long id = stubCreate();
        PlacedOrder o = order();
        payments.start(o.number());
        expire(o);
        stubStatus(id, "PAID");

        notifyPaid(id, HttpStatus.OK);

        assertThat(status(o)).isEqualTo("PAID");
        assertThat(onHand()).isEqualTo(4);
        assertThat(TestCatalog.reserved(jdbc, sku)).isZero();
    }

    @Test
    void latePaymentIsRefundedOnceWhenStockIsGone() {
        long id = stubCreate();
        PlacedOrder o = order();
        payments.start(o.number());
        expire(o);
        jdbc.sql("update sku set stock_on_hand = 0 where id = ?").param(sku).update();
        stubStatus(id, "PAID");
        stubRefund(id);

        notifyPaid(id, HttpStatus.OK);
        notifyPaid(id, HttpStatus.OK);

        refundedExactlyOnce(id);
        assertThat(status(o)).isEqualTo("EXPIRED");
        assertThat(paymentState(id)).isEqualTo("REFUNDED");
    }

    @Test
    void failedRefundIsRetriedByTheNextNotification() {
        long id = stubCreate();
        PlacedOrder o = order();
        payments.start(o.number());
        expire(o);
        jdbc.sql("update sku set stock_on_hand = 0 where id = ?").param(sku).update();
        stubStatus(id, "PAID");
        gopay.stubFor(post("/api/payments/payment/" + id + "/refund").willReturn(serverError()));
        assertThat(mvc.get().uri("/api/payments/gopay/notify?id=" + id)).satisfies(r ->
            assertThat(r.getUnresolvedException() != null || r.getResponse().getStatus() >= 500).isTrue());   // so GoPay tries again
        assertThat(paymentState(id)).isNotEqualTo("REFUNDED");

        stubRefund(id);
        notifyPaid(id, HttpStatus.OK);
        assertThat(paymentState(id)).isEqualTo("REFUNDED");
    }

    @Test
    void secondCardPaymentForAPaidOrderIsRefunded() {
        long first = stubCreate();
        PlacedOrder o = order();
        payments.start(o.number());
        long second = stubCreate();
        payments.payAgain(orders.findByNumber(o.number()).orElseThrow());
        stubStatus(first, "PAID");
        stubStatus(second, "PAID");
        stubRefund(second);

        notifyPaid(first, HttpStatus.OK);
        notifyPaid(second, HttpStatus.OK);

        refundedExactlyOnce(second);
        assertThat(paymentState(first)).isEqualTo("PAID");
        assertThat(onHand()).isEqualTo(4);                                    // delivered once, not twice
    }

    @Test
    void returningCustomerSeesThePaidOrderBeforeTheNotification() {
        long id = stubCreate();
        PlacedOrder o = order();
        payments.start(o.number());
        stubStatus(id, "PAID");
        assertThat(mvc.get().uri("/api/orders/by-token/{t}", o.token()))
            .hasStatusOk().bodyJson().extractingPath("$.order.status").isEqualTo("PAID");
    }

    @Test
    void cancellingAPaidOrderRefundsItAndRestocks() {
        long id = stubCreate();
        PlacedOrder o = order();
        payments.start(o.number());
        stubStatus(id, "PAID");
        stubRefund(id);
        notifyPaid(id, HttpStatus.OK);
        assertThat(onHand()).isEqualTo(4);

        orders.cancel(o.number(), "test");

        assertThat(onHand()).isEqualTo(5);
        Awaitility.await().atMost(Duration.ofSeconds(5)).until(() -> paymentState(id).equals("REFUNDED"));
        refundedExactlyOnce(id);
    }

    @Test
    void madeUpPaymentIdIsNotFound() {
        notifyPaid(42, HttpStatus.NOT_FOUND);
    }

    private void expire(PlacedOrder o) {
        jdbc.sql("update orders set reserved_until = now() - interval '1 minute' where number = ?").param(o.number()).update();
        orders.expire(jdbc.sql("select id from orders where number = ?").param(o.number()).query(Long.class).single());
    }
}
