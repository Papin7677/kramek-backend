package cz.kramek;

import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Every night the public demo forgets orders older than 7 days and refills its shelves. */
@Component
@Profile("demo")
class DemoReset {
    private static final String OLD_ORDERS = "(select id from orders where created_at < now() - interval '7 days')";
    private static final String OLD_NUMBERS = "(select number from orders where created_at < now() - interval '7 days')";

    private final JdbcClient jdbc;

    DemoReset(JdbcClient jdbc) { this.jdbc = jdbc; }

    // Children before parents, so no foreign key blocks a delete. The longest reservation lasts
    // 5 days, so nothing deleted here can still be holding stock.
    @Scheduled(cron = "0 0 3 * * *", zone = "Europe/Prague")
    @Transactional
    void nightlyReset() {
        jdbc.sql("delete from payment_event where payment_id in (select id from payment where order_number in " + OLD_NUMBERS + ")").update();
        jdbc.sql("delete from payment where order_number in " + OLD_NUMBERS).update();
        jdbc.sql("delete from shipment where order_number in " + OLD_NUMBERS).update();
        jdbc.sql("delete from stock_reservation where order_id in " + OLD_ORDERS).update();
        jdbc.sql("delete from order_status_history where order_id in " + OLD_ORDERS).update();
        jdbc.sql("delete from order_line where order_id in " + OLD_ORDERS).update();
        jdbc.sql("delete from orders where created_at < now() - interval '7 days'").update();
        jdbc.sql("delete from outbox_email where created_at < now() - interval '7 days'").update();
        jdbc.sql("delete from event_publication where completion_date < now() - interval '7 days'").update();
        jdbc.sql("update sku set stock_on_hand = greatest(stock_on_hand, stock_reserved + 10)").update();
    }
}
