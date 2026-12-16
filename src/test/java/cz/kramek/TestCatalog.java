package cz.kramek;

import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Throwaway SKUs for tests that change stock. Each gets its own product, created inactive, so it
 * never shows up in the catalogue listing that ProductApiTest counts, and no test shares stock.
 */
public final class TestCatalog {
    private TestCatalog() {}

    public static long insertSku(JdbcClient jdbc, int stock, long priceGrossHal, int vatRate) {
        String slug = "test-" + UUID.randomUUID();
        long productId = jdbc.sql("""
            insert into product (slug, name, category_id, vat_rate, active)
            values (:slug, 'Test product', (select id from category where slug = 'kava'), :vat, false)
            returning id
            """).param("slug", slug).param("vat", vatRate).query(Long.class).single();
        return jdbc.sql("""
            insert into sku (product_id, code, name, price_gross_hal, weight_grams, stock_on_hand)
            values (:product, :code, '250 g', :price, 270, :stock)
            returning id
            """).param("product", productId).param("code", "TEST-" + UUID.randomUUID())
            .param("price", priceGrossHal).param("stock", stock)
            .query(Long.class).single();
    }

    public static int reserved(JdbcClient jdbc, long skuId) {
        return jdbc.sql("select stock_reserved from sku where id = ?").param(skuId).query(Integer.class).single();
    }
}
