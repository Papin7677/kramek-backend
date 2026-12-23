package cz.kramek.checkout;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

import java.time.Year;
import java.time.ZoneId;
import java.util.UUID;

import jakarta.servlet.http.Cookie;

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

import com.jayway.jsonpath.JsonPath;

import cz.kramek.TestCatalog;
import cz.kramek.TestcontainersConfiguration;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("dev")          // same configuration as the other API tests, so the context is reused
class CheckoutApiTest {

    static final String HOME = """
        {"email":"jana@example.cz","phone":"+420 777 123 456","firstName":"Jana","lastName":"Nováková",
         "shippingMethod":"PACKETA_HOME","street":"Letenská 1","city":"Praha","zip":"118 00",
         "paymentMethod":"BANK_TRANSFER"}""";

    @Autowired MockMvcTester mvc;
    @Autowired JdbcClient jdbc;

    Cookie cartWith(long skuId, int quantity) {
        return mvc.put().uri("/api/cart/lines/{id}", skuId).with(csrf())
            .contentType(MediaType.APPLICATION_JSON).content("{\"quantity\": " + quantity + "}")
            .exchange().getResponse().getCookie("cart_id");
    }

    MvcTestResult checkout(Cookie cart, UUID key, String body) {
        var req = mvc.post().uri("/api/checkout").with(csrf())
            .header("Idempotency-Key", key.toString())
            .contentType(MediaType.APPLICATION_JSON).content(body);
        if (cart != null) req = req.cookie(cart);
        return req.exchange();
    }

    static String orderNumber(MvcTestResult r) throws Exception {
        return JsonPath.read(r.getResponse().getContentAsString(), "$.orderNumber");
    }

    long orderTotal(String number, String column) {
        return jdbc.sql("select " + column + " from orders where number = ?").param(number).query(Long.class).single();
    }

    @Test
    void placesTheOrderReservesStockAndEmptiesTheCart() throws Exception {
        long sku = TestCatalog.insertSku(jdbc, 10, 28900, 12);
        Cookie cart = cartWith(sku, 2);

        MvcTestResult result = checkout(cart, UUID.randomUUID(), HOME);
        assertThat(result).hasStatus(HttpStatus.CREATED);
        assertThat(orderNumber(result)).startsWith(String.valueOf(Year.now(ZoneId.of("Europe/Prague")).getValue()));
        assertThat(TestCatalog.reserved(jdbc, sku)).isEqualTo(2);
        assertThat(mvc.get().uri("/api/cart").cookie(cart))
            .bodyJson().extractingPath("$.lines.length()").isEqualTo(0);
    }

    @Test
    void sameIdempotencyKeyGivesTheSameOrderAndReservesOnce() throws Exception {
        long sku = TestCatalog.insertSku(jdbc, 10, 28900, 12);
        Cookie cart = cartWith(sku, 1);
        UUID key = UUID.randomUUID();

        String first = orderNumber(checkout(cart, key, HOME));
        MvcTestResult again = checkout(cart, key, HOME);      // the cart is empty by now
        assertThat(again).hasStatus(HttpStatus.CREATED);
        assertThat(orderNumber(again)).isEqualTo(first);
        assertThat(TestCatalog.reserved(jdbc, sku)).isEqualTo(1);
    }

    @Test
    void totalsIncludeShippingAndItsVat() throws Exception {
        long sku = TestCatalog.insertSku(jdbc, 10, 28900, 12);          // a 289 Kč coffee, 12 % VAT
        String number = orderNumber(checkout(cartWith(sku, 1), UUID.randomUUID(), HOME));

        assertThat(orderTotal(number, "items_gross_hal")).isEqualTo(28900);
        assertThat(orderTotal(number, "shipping_gross_hal")).isEqualTo(11900);   // home delivery, under 2 000 Kč
        assertThat(orderTotal(number, "total_gross_hal")).isEqualTo(40800);
        // VAT in the coffee (3096) plus VAT in the shipping, which follows the goods' 12 % rate (1275)
        assertThat(orderTotal(number, "total_vat_hal")).isEqualTo(3096 + 1275);
    }

    @Test
    void shippingIsFreeFromTheThreshold() throws Exception {
        long sku = TestCatalog.insertSku(jdbc, 10, 100000, 21);         // 1 000 Kč each
        String number = orderNumber(checkout(cartWith(sku, 2), UUID.randomUUID(), HOME));
        assertThat(orderTotal(number, "shipping_gross_hal")).isZero();
        assertThat(orderTotal(number, "total_gross_hal")).isEqualTo(200000);
    }

    @Test
    void notEnoughStockIsAConflictListingTheSku() throws Exception {
        long sku = TestCatalog.insertSku(jdbc, 3, 28900, 12);
        Cookie cart = cartWith(sku, 3);
        jdbc.sql("update sku set stock_on_hand = 1 where id = ?").param(sku).update();   // sold elsewhere meanwhile

        MvcTestResult result = checkout(cart, UUID.randomUUID(), HOME);
        assertThat(result).hasStatus(HttpStatus.CONFLICT);
        assertThat(result).bodyJson().extractingPath("$.skuIds[0]").isEqualTo((int) sku);
        assertThat(TestCatalog.reserved(jdbc, sku)).isZero();             // nothing half-reserved
    }

    @Test
    void shippingPricesArePublic() {
        assertThat(mvc.get().uri("/api/checkout/shipping-options")).hasStatusOk()
            .bodyJson().extractingPath("$[0].priceHal").isEqualTo(7900);
    }

    @Test
    void emptyCartIsUnprocessable() {
        assertThat(checkout(null, UUID.randomUUID(), HOME)).hasStatus(HttpStatus.UNPROCESSABLE_ENTITY);
    }

    @Test
    void pickupWithoutPointIsABadRequest() {
        long sku = TestCatalog.insertSku(jdbc, 10, 28900, 12);
        String pickup = HOME.replace("PACKETA_HOME", "PACKETA_PICKUP");
        assertThat(checkout(cartWith(sku, 1), UUID.randomUUID(), pickup)).hasStatus(HttpStatus.BAD_REQUEST);
    }

    @Test
    void pickupPointIsLookedUpNotTrusted() throws Exception {
        long sku = TestCatalog.insertSku(jdbc, 10, 28900, 12);
        String pickup = HOME.replace("\"PACKETA_HOME\"", "\"PACKETA_PICKUP\",\"packetaPointId\":\"%s\",\"packetaPointName\":\"Moje garáž\"");

        assertThat(checkout(cartWith(sku, 1), UUID.randomUUID(), pickup.formatted("1234"))).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(TestCatalog.reserved(jdbc, sku)).isZero();

        String number = orderNumber(checkout(cartWith(sku, 1), UUID.randomUUID(), pickup.formatted("9001")));
        assertThat(jdbc.sql("select packeta_point_name from orders where number = ?").param(number).query(String.class).single())
            .isEqualTo("Z-BOX Praha 1, Testovací 1");
    }

    @Test
    void missingIdempotencyKeyIsABadRequest() {
        long sku = TestCatalog.insertSku(jdbc, 10, 28900, 12);
        assertThat(mvc.post().uri("/api/checkout").with(csrf()).cookie(cartWith(sku, 1))
                .contentType(MediaType.APPLICATION_JSON).content(HOME))
            .hasStatus(HttpStatus.BAD_REQUEST);
    }
}
