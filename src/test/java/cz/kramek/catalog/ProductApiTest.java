package cz.kramek.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import cz.kramek.TestcontainersConfiguration;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("dev")          // loads the demo products
class ProductApiTest {

    @Autowired
    MockMvcTester mvc;

    @Test
    void listsAllActiveProducts() {
        assertThat(mvc.get().uri("/api/products"))
            .hasStatusOk()
            .bodyJson().extractingPath("$.length()").isEqualTo(4);
    }

    @Test
    void returnsSkusOfOneProduct() {
        assertThat(mvc.get().uri("/api/products/brazil-cerrado"))
            .hasStatusOk()
            .bodyJson().extractingPath("$.skus.length()").isEqualTo(2);
    }

    @Test
    void unknownProductIsNotFound() {
        assertThat(mvc.get().uri("/api/products/does-not-exist"))
            .hasStatus(HttpStatus.NOT_FOUND);
    }

    // The fields the storefront needs beyond the guide's records.
    @Test
    void returnsStorefrontFields() {
        var json = assertThat(mvc.get().uri("/api/products/ethiopia-yirgacheffe")).hasStatusOk().bodyJson();
        json.extractingPath("$.featured").isEqualTo(true);
        json.extractingPath("$.category.slug").isEqualTo("kava");
        json.extractingPath("$.details[0].label").isEqualTo("Původ");
        json.extractingPath("$.skus[0].netGrams").isEqualTo(250);
    }
}
