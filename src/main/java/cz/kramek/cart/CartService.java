package cz.kramek.cart;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import cz.kramek.cart.CartViews.CartLineView;
import cz.kramek.cart.CartViews.CartView;
import cz.kramek.catalog.CatalogService;
import cz.kramek.catalog.SkuInfo;
import cz.kramek.shared.Money;

/** A guest cart: plain rows, so JdbcClient fits better than JPA. Prices always come from the catalogue. */
@Service
public class CartService {
    private final JdbcClient jdbc;
    private final CatalogService catalog;

    CartService(JdbcClient jdbc, CatalogService catalog) {
        this.jdbc = jdbc;
        this.catalog = catalog;
    }

    public UUID create() {
        UUID id = UUID.randomUUID();
        jdbc.sql("insert into cart (id) values (?)").param(id).update();
        return id;
    }

    public boolean exists(UUID cartId) {
        return jdbc.sql("select count(*) from cart where id = ?").param(cartId).query(Long.class).single() > 0;
    }

    @Transactional
    public void setQuantity(UUID cartId, long skuId, int quantity) {
        SkuInfo sku = catalog.skuInfo(List.of(skuId)).get(skuId);
        if (sku == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Unknown SKU");
        // Only a courtesy: real protection against overselling happens at checkout.
        if (quantity > sku.available()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only " + sku.available() + " in stock");
        }
        jdbc.sql("""
            insert into cart_line (cart_id, sku_id, quantity) values (:cart, :sku, :qty)
            on conflict (cart_id, sku_id) do update set quantity = excluded.quantity
            """).param("cart", cartId).param("sku", skuId).param("qty", quantity).update();
        jdbc.sql("update cart set updated_at = now() where id = ?").param(cartId).update();
    }

    public void removeLine(UUID cartId, long skuId) {
        jdbc.sql("delete from cart_line where cart_id = ? and sku_id = ?").params(cartId, skuId).update();
    }

    public Map<Long, Integer> quantities(UUID cartId) {
        return jdbc.sql("select sku_id, quantity from cart_line where cart_id = ?").param(cartId)
            .query((rs, n) -> Map.entry(rs.getLong("sku_id"), rs.getInt("quantity")))
            .list().stream().collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
    }

    public CartView view(UUID cartId) {
        Map<Long, Integer> qty = quantities(cartId);
        Map<Long, SkuInfo> skus = catalog.skuInfo(qty.keySet());
        List<CartLineView> lines = qty.entrySet().stream()
            .map(e -> {
                SkuInfo s = skus.get(e.getKey());
                if (s == null) return null;               // SKU no longer in the catalogue
                long lineTotal = new Money(s.priceGrossHal()).times(e.getValue()).hal();
                return new CartLineView(s.id(), s.code(), s.productName(), s.skuName(), s.priceGrossHal(),
                    e.getValue(), lineTotal, s.available());
            })
            .filter(Objects::nonNull)
            .sorted(Comparator.comparing(CartLineView::code))
            .toList();
        long total = lines.stream().map(l -> new Money(l.lineTotalHal())).reduce(Money.ZERO, Money::plus).hal();
        return new CartView(lines, total);
    }

    /** Forgotten carts are deleted nightly after 30 days, the lifetime of their cookie. */
    @Scheduled(cron = "0 30 3 * * *", zone = "Europe/Prague")
    void deleteOldCarts() {
        jdbc.sql("delete from cart where updated_at < now() - interval '30 days'").update();
    }

    public void clear(UUID cartId) {
        jdbc.sql("delete from cart_line where cart_id = ?").param(cartId).update();
    }
}
