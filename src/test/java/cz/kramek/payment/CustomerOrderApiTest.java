package cz.kramek.payment;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.UUID;

import org.awaitility.Awaitility;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import cz.kramek.RecordingMailer;
import cz.kramek.TestCatalog;
import cz.kramek.TestOrders;
import cz.kramek.TestcontainersConfiguration;
import cz.kramek.cart.CartService;
import cz.kramek.checkout.CheckoutService;
import cz.kramek.order.PaymentMethod;
import cz.kramek.order.PlacedOrder;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("dev")
class CustomerOrderApiTest {

    @Autowired MockMvcTester mvc;
    @Autowired CheckoutService checkout;
    @Autowired CartService carts;
    @Autowired PaymentService payments;
    @Autowired JdbcClient jdbc;
    @Autowired RecordingMailer mailer;

    PlacedOrder transferOrder() {
        long sku = TestCatalog.insertSku(jdbc, 10, 28900, 12);
        PlacedOrder placed = TestOrders.place(carts, checkout, sku, 1, PaymentMethod.BANK_TRANSFER);
        payments.start(placed.number());
        return placed;
    }

    @Test
    void unpaidTransferShowsBankDetailsAndQrCode() {
        PlacedOrder placed = transferOrder();
        var page = assertThat(mvc.get().uri("/api/orders/by-token/{t}", placed.token())).hasStatusOk().bodyJson();
        page.extractingPath("$.bankTransfer.variableSymbol").isEqualTo(placed.number());
        page.extractingPath("$.bankTransfer.amountHal").isEqualTo(40800);
        page.extractingPath("$.canPay").isEqualTo(false);

        assertThat(mvc.get().uri("/api/orders/by-token/{t}/qr.svg", placed.token()))
            .hasStatusOk().hasHeader("Cache-Control", "no-store").bodyText().startsWith("<svg");
    }

    @Test
    void startingATransferTwiceRecordsItOnce() {
        PlacedOrder placed = transferOrder();
        payments.start(placed.number());
        assertThat(jdbc.sql("select count(*) from payment where order_number = ?").param(placed.number())
            .query(Long.class).single()).isEqualTo(1);
    }

    @Test
    void qrCodeIsGoneOnceTheOrderIsNoLongerPending() {
        PlacedOrder placed = transferOrder();
        jdbc.sql("update orders set status = 'PAID' where number = ?").param(placed.number()).update();
        assertThat(mvc.get().uri("/api/orders/by-token/{t}/qr.svg", placed.token())).hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void unknownTokenIsNotFound() {
        assertThat(mvc.get().uri("/api/orders/by-token/{t}", UUID.randomUUID())).hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void orderPlacedEmailIsSentAfterCommitWithLinesAndTotal() {
        PlacedOrder placed = transferOrder();
        Awaitility.await().atMost(Duration.ofSeconds(5)).until(() -> !mailer.about(placed.number()).isEmpty());
        var mail = mailer.about(placed.number()).getFirst();
        assertThat(mail.subject()).isEqualTo("Objednávka " + placed.number() + " přijata");
        assertThat(mail.html()).contains("Test product, 250 g").contains("408,00").contains("/objednavka/" + placed.token());
    }
}
