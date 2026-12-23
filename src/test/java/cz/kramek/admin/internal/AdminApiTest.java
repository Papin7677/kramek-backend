package cz.kramek.admin.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import java.time.Duration;

import org.awaitility.Awaitility;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import cz.kramek.RecordingMailer;
import cz.kramek.TestCatalog;
import cz.kramek.TestOrders;
import cz.kramek.TestcontainersConfiguration;
import cz.kramek.cart.CartService;
import cz.kramek.checkout.CheckoutService;
import cz.kramek.order.PaymentMethod;
import cz.kramek.order.PlacedOrder;
import cz.kramek.payment.PaymentService;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("dev")
class AdminApiTest {
    static final RequestPostProcessor ADMIN = user("admin@kramek.example").roles("ADMIN");
    static final RequestPostProcessor DEMO = user("demo@kramek.example").roles("ADMIN_READONLY");

    @Autowired MockMvcTester mvc;
    @Autowired CheckoutService checkout;
    @Autowired CartService carts;
    @Autowired PaymentService payments;
    @Autowired JdbcClient jdbc;
    @Autowired RecordingMailer mailer;

    long sku;
    PlacedOrder order;

    @BeforeEach
    void transferOrder() {
        sku = TestCatalog.insertSku(jdbc, 10, 28900, 12);
        order = TestOrders.place(carts, checkout, sku, 2, PaymentMethod.BANK_TRANSFER);
        payments.start(order.number());
    }

    MvcTestResult act(String action, RequestPostProcessor who) {
        return mvc.post().uri("/api/admin/orders/{n}/actions/{a}", order.number(), action).with(csrf()).with(who).exchange();
    }

    MvcTestResult detail(RequestPostProcessor who) {
        return mvc.get().uri("/api/admin/orders/{n}", order.number()).with(who).exchange();
    }

    int onHand() {
        return jdbc.sql("select stock_on_hand from sku where id = ?").param(sku).query(Integer.class).single();
    }

    @Test
    void realLoginWorksAndWrongPasswordDoesNot() {
        assertThat(login("demo@kramek.example", "demo")).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(login("demo@kramek.example", "wrong")).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(login("nobody@kramek.example", "demo")).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    private MvcTestResult login(String user, String password) {
        return mvc.post().uri("/api/admin/login").with(csrf()).param("username", user).param("password", password).exchange();
    }

    @Test
    void strangersGet401AndUnknownPathsStayClosed() {
        assertThat(mvc.get().uri("/api/admin/orders")).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(mvc.get().uri("/api/something-new").with(ADMIN)).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(mvc.get().uri("/actuator/env").with(ADMIN)).hasStatus(HttpStatus.FORBIDDEN);
    }

    @Test
    void orderTravelsFromPaidToDeliveredWithPacketAndEmails() {
        assertThat(act("MARK_PAID", ADMIN)).hasStatusOk().bodyJson().extractingPath("$.order.status").isEqualTo("PAID");
        assertThat(onHand()).isEqualTo(8);
        assertThat(act("MARK_PACKED", ADMIN)).hasStatusOk();
        Awaitility.await().atMost(Duration.ofSeconds(5)).untilAsserted(() ->
            assertThat(detail(ADMIN)).bodyJson().extractingPath("$.shipment.packetId").isEqualTo("MOCK-" + order.number()));
        assertThat(act("MARK_SHIPPED", ADMIN)).hasStatusOk();
        assertThat(act("MARK_DELIVERED", ADMIN)).hasStatusOk().bodyJson().extractingPath("$.allowedActions.length()").isEqualTo(0);
        Awaitility.await().atMost(Duration.ofSeconds(5)).untilAsserted(() ->
            assertThat(mailer.about(order.number())).extracting(RecordingMailer.Mail::subject)
                .anyMatch(s -> s.endsWith("zaplacena")).anyMatch(s -> s.endsWith("odeslána")));
        assertThat(detail(ADMIN)).bodyJson().extractingPath("$.payments[0].state").isEqualTo("PAID");
        assertThat(detail(ADMIN)).bodyJson().extractingPath("$.history.length()").isEqualTo(5);
    }

    @Test
    void impossibleActionIsAConflictNotAnError() {
        assertThat(act("MARK_SHIPPED", ADMIN)).hasStatus(HttpStatus.CONFLICT);
        assertThat(act("MARK_PAID", ADMIN)).hasStatusOk();
        assertThat(act("MARK_PAID", ADMIN)).hasStatus(HttpStatus.CONFLICT);           // the second of two clicks
        assertThat(onHand()).isEqualTo(8);
    }

    @Test
    void cancellingAnUnpaidOrderReleasesItsStock() {
        assertThat(TestCatalog.reserved(jdbc, sku)).isEqualTo(2);
        assertThat(act("CANCEL", ADMIN)).hasStatusOk();
        assertThat(TestCatalog.reserved(jdbc, sku)).isZero();
        assertThat(onHand()).isEqualTo(10);
    }

    @Test
    void cancellingAPaidTransferRestocksAndFlagsTheRefund() {
        act("MARK_PAID", ADMIN);
        assertThat(act("CANCEL", ADMIN)).hasStatusOk();
        assertThat(onHand()).isEqualTo(10);
        Awaitility.await().atMost(Duration.ofSeconds(5)).untilAsserted(() ->
            assertThat(detail(ADMIN)).bodyJson().extractingPath("$.payments[0].state").isEqualTo("REFUND_DUE"));
    }

    @Test
    void readOnlyLoginCanLookButNotTouch() {
        assertThat(act("MARK_PAID", DEMO)).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(mvc.put().uri("/api/admin/stock/{id}", sku).with(csrf()).with(DEMO)
            .contentType(MediaType.APPLICATION_JSON).content("{\"stockOnHand\":1}")).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(mvc.get().uri("/api/admin/me").with(DEMO)).bodyJson().extractingPath("$.readOnly").isEqualTo(true);
    }

    @Test
    void readOnlyLoginNeverSeesPersonalData() {
        assertThat(detail(DEMO)).hasStatusOk().bodyText()
            .doesNotContain("test@example.cz", "777123456", "Nováková", "Letenská", order.token().toString());
        assertThat(detail(ADMIN)).bodyText().contains("test@example.cz", "Nováková");
        assertThat(mvc.get().uri("/api/admin/orders").with(DEMO)).bodyText().doesNotContain("test@example.cz");
        assertThat(mvc.get().uri("/api/admin/orders?q=test@").with(DEMO)).bodyJson().extractingPath("$.total").isEqualTo(0);
    }

    @Test
    void searchFindsByNumberEmailAndStatus() {
        assertThat(mvc.get().uri("/api/admin/orders?q=" + order.number()).with(ADMIN)).bodyJson().extractingPath("$.total").isEqualTo(1);
        assertThat(mvc.get().uri("/api/admin/orders?q={q}", "TEST@example").with(ADMIN)).bodyJson()
            .extractingPath("$.items[0].email").isEqualTo("test@example.cz");
        assertThat(mvc.get().uri("/api/admin/orders?status=DELIVERED&q=" + order.number()).with(ADMIN)).bodyJson()
            .extractingPath("$.total").isEqualTo(0);
        assertThat(mvc.get().uri("/api/admin/orders?q={q}", "%").with(ADMIN)).bodyJson().extractingPath("$.total").isEqualTo(0);
    }

    @Test
    void stockCannotDropBelowWhatIsReserved() {
        assertThat(setStock(1)).hasStatus(HttpStatus.CONFLICT);                        // 2 are reserved
        assertThat(setStock(2)).hasStatusOk();
        assertThat(onHand()).isEqualTo(2);
        assertThat(setStock(-1)).hasStatus(HttpStatus.BAD_REQUEST);
    }

    private MvcTestResult setStock(int n) {
        return mvc.put().uri("/api/admin/stock/{id}", sku).with(csrf()).with(ADMIN)
            .contentType(MediaType.APPLICATION_JSON).content("{\"stockOnHand\":" + n + "}").exchange();
    }

    @Test
    void vatRowsAddUpToTheOrder() {
        // 2 x 289 Kč at 12 % + 119 Kč shipping
        assertThat(detail(ADMIN)).bodyJson().extractingPath("$.vat[0].grossHal").isEqualTo(69700);
        long total = jdbc.sql("select total_vat_hal from orders where number = ?").param(order.number()).query(Long.class).single();
        assertThat(detail(ADMIN)).bodyJson().extractingPath("$.vat[0].vatHal").isEqualTo((int) total);
    }

    @Test
    void mockModeHasNoLabel() {
        assertThat(mvc.get().uri("/api/admin/orders/{n}/label.pdf", order.number()).with(ADMIN)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(mvc.get().uri("/api/admin/orders/{n}/label.pdf", order.number()).with(DEMO)).hasStatus(HttpStatus.FORBIDDEN);
    }
}
