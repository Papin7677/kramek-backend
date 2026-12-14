package cz.kramek.cart;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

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

import cz.kramek.TestcontainersConfiguration;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("dev")          // same configuration as ProductApiTest, so the context is reused
class CartApiTest {

    @Autowired
    MockMvcTester mvc;

    @Autowired
    JdbcClient jdbc;

    long skuId(String code) {
        return jdbc.sql("select id from sku where code = ?").param(code).query(Long.class).single();
    }

    MvcTestResult put(long skuId, String body, Cookie... cookies) {
        var req = mvc.put().uri("/api/cart/lines/{id}", skuId).with(csrf())
            .contentType(MediaType.APPLICATION_JSON).content(body);
        if (cookies.length > 0) req = req.cookie(cookies);
        return req.exchange();
    }

    @Test
    void newCartGetsAnHttpOnlyCookie() {
        MvcTestResult result = put(skuId("ETH-YIRG-250-BEANS"), "{\"quantity\": 2}");
        assertThat(result).hasStatusOk();
        assertThat(result).bodyJson().extractingPath("$.itemsTotalHal").isEqualTo(57800);

        Cookie cookie = result.getResponse().getCookie("cart_id");
        assertThat(cookie).isNotNull();
        assertThat(cookie.isHttpOnly()).isTrue();

        // The same cookie finds the same cart.
        assertThat(mvc.get().uri("/api/cart").cookie(cookie))
            .bodyJson().extractingPath("$.lines[0].quantity").isEqualTo(2);
    }

    @Test
    void changingQuantityReplacesItAndDeletingRemovesTheLine() {
        long sku = skuId("BRA-CERR-250-GROUND");
        Cookie cookie = put(sku, "{\"quantity\": 1}").getResponse().getCookie("cart_id");

        assertThat(put(sku, "{\"quantity\": 3}", cookie))
            .hasStatusOk().bodyJson().extractingPath("$.itemsTotalHal").isEqualTo(74700);

        assertThat(mvc.delete().uri("/api/cart/lines/{id}", sku).with(csrf()).cookie(cookie))
            .hasStatusOk().bodyJson().extractingPath("$.lines.length()").isEqualTo(0);
    }

    @Test
    void quantityAboveStockIsAConflict() {
        assertThat(put(skuId("GRINDER-HAND"), "{\"quantity\": 4}"))   // 3 in stock
            .hasStatus(HttpStatus.CONFLICT);
    }

    @Test
    void quantityZeroIsABadRequest() {
        assertThat(put(skuId("KETTLE-08"), "{\"quantity\": 0}"))
            .hasStatus(HttpStatus.BAD_REQUEST);
    }

    @Test
    void unknownSkuIsNotFound() {
        assertThat(put(999_999, "{\"quantity\": 1}")).hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void writeWithoutCsrfTokenIsForbidden() {
        assertThat(mvc.put().uri("/api/cart/lines/{id}", skuId("KETTLE-08"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"quantity\": 1}"))
            .hasStatus(HttpStatus.FORBIDDEN);
    }

    @Test
    void emptyCartWithoutCookie() {
        assertThat(mvc.get().uri("/api/cart"))
            .hasStatusOk().bodyJson().extractingPath("$.itemsTotalHal").isEqualTo(0);
    }
}
