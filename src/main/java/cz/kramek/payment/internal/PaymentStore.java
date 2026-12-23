package cz.kramek.payment.internal;

import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import cz.kramek.payment.PaymentView;

/** The payment and payment_event tables. */
@Repository
public class PaymentStore {
    public record Stored(long id, String orderNumber, String providerPaymentId, String state, long amountHal,
                         String gatewayUrl) {}

    private static final String COLUMNS =
        "select id, order_number, provider_payment_id, state, amount_hal, gateway_url from payment ";

    private final JdbcClient jdbc;

    PaymentStore(JdbcClient jdbc) { this.jdbc = jdbc; }

    /** Repeating it is harmless: one transfer per order. */
    public void recordTransfer(String orderNumber, long amountHal) {
        jdbc.sql("""
            insert into payment (order_number, provider, state, amount_hal) values (?, 'BANK_TRANSFER', 'WAITING', ?)
            on conflict (order_number) where provider = 'BANK_TRANSFER' do nothing
            """).params(orderNumber, amountHal).update();
    }

    public void recordGoPay(String orderNumber, GoPayPayment p, long amountHal) {
        jdbc.sql("""
            insert into payment (order_number, provider, provider_payment_id, state, amount_hal, gateway_url)
            values (?, 'GOPAY', ?, ?, ?, ?)
            """).params(orderNumber, Long.toString(p.id()), p.state(), amountHal, p.gwUrl()).update();
    }

    public Optional<Stored> latestGoPay(String orderNumber) {
        return jdbc.sql(COLUMNS + "where order_number = ? and provider = 'GOPAY' order by id desc limit 1")
            .param(orderNumber).query(Stored.class).optional();
    }

    public List<Stored> paidGoPay(String orderNumber) {
        return jdbc.sql(COLUMNS + "where order_number = ? and provider = 'GOPAY' and state = 'PAID'")
            .param(orderNumber).query(Stored.class).list();
    }

    public Optional<Stored> find(long goPayId) {
        return jdbc.sql(COLUMNS + "where provider_payment_id = ?").param(Long.toString(goPayId))
            .query(Stored.class).optional();
    }

    public List<PaymentView> viewsFor(String orderNumber) {
        return jdbc.sql("""
            select id, provider, provider_payment_id, state, amount_hal, created_at from payment
             where order_number = ? order by id
            """).param(orderNumber).query((rs, n) -> new PaymentView(rs.getString("provider"),
                rs.getString("provider_payment_id"), rs.getString("state"), rs.getLong("amount_hal"),
                rs.getTimestamp("created_at").toInstant(), events(rs.getLong("id")))).list();
    }

    private List<PaymentView.PaymentEvent> events(long paymentId) {
        return jdbc.sql("select state, received_at from payment_event where payment_id = ? order by id").param(paymentId)
            .query((rs, n) -> new PaymentView.PaymentEvent(rs.getString("state"), rs.getTimestamp("received_at").toInstant()))
            .list();
    }

    /** Locks the row until the transaction ends, so parallel notifications take turns. */
    public Stored lock(long goPayId) {
        return jdbc.sql(COLUMNS + "where provider_payment_id = ? for update").param(Long.toString(goPayId))
            .query(Stored.class).single();
    }

    public void setState(long id, String state) {
        jdbc.sql("update payment set state = ?, updated_at = now() where id = ?").params(state, id).update();
    }

    public void setTransferState(String orderNumber, String state) {
        jdbc.sql("update payment set state = ?, updated_at = now() where order_number = ? and provider = 'BANK_TRANSFER'")
            .params(state, orderNumber).update();
    }

    /** True at most once every ten seconds per payment: polling order pages must not flood GoPay. */
    public boolean mayCheck(long id) {
        return jdbc.sql("""
            update payment set last_checked_at = now()
             where id = ? and (last_checked_at is null or last_checked_at < now() - interval '10 seconds')
            """).param(id).update() == 1;
    }

    public void recordEvent(long paymentId, String state, String rawJson) {
        jdbc.sql("insert into payment_event (payment_id, state, raw) values (?, ?, cast(? as jsonb))")
            .params(paymentId, state, rawJson).update();
    }
}
