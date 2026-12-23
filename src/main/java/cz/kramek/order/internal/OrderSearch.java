package cz.kramek.order.internal;

import java.util.List;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import cz.kramek.order.OrderStatus;
import cz.kramek.order.OrderSummary;
import cz.kramek.order.PaymentMethod;
import cz.kramek.shared.PageView;

/** The admin's order list. */
@Repository
public class OrderSearch {
    // position() instead of LIKE: a % or _ typed into the search box has no special meaning.
    private static final String WHERE = """
         where (cast(:status as text) is null or status = :status)
           and (:query = '' or position(lower(:query) in lower(email)) > 0 or position(:query in number) > 0)
        """;

    private final JdbcClient jdbc;

    OrderSearch(JdbcClient jdbc) { this.jdbc = jdbc; }

    public PageView<OrderSummary> find(OrderStatus status, String query, int page, int size) {
        String s = status == null ? null : status.name();
        String q = query == null ? "" : query.strip();
        List<OrderSummary> items = jdbc.sql("""
                select number, status, email, payment_method, total_gross_hal, created_at from orders
                """ + WHERE + " order by created_at desc, id desc limit :size offset :offset")
            .param("status", s).param("query", q).param("size", size).param("offset", (long) page * size)
            .query((rs, n) -> new OrderSummary(rs.getString("number"), OrderStatus.valueOf(rs.getString("status")),
                rs.getString("email"), PaymentMethod.valueOf(rs.getString("payment_method")),
                rs.getLong("total_gross_hal"), rs.getTimestamp("created_at").toInstant())).list();
        long total = jdbc.sql("select count(*) from orders" + WHERE)
            .param("status", s).param("query", q).query(Long.class).single();
        return new PageView<>(items, page, size, total);
    }
}
