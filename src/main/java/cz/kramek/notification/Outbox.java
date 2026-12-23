package cz.kramek.notification;

import java.util.List;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Emails the public demo stored instead of sending. Always empty outside the demo profile. */
@Component
public class Outbox {
    private final JdbcClient jdbc;

    Outbox(JdbcClient jdbc) { this.jdbc = jdbc; }

    public void store(String recipient, String subject, String html) {
        jdbc.sql("insert into outbox_email (recipient, subject, html) values (?, ?, ?)")
            .params(recipient, subject, html).update();
    }

    public List<OutboxEmail> latest() {
        return jdbc.sql("select id, recipient, subject, html, created_at from outbox_email order by id desc limit 50")
            .query((rs, n) -> new OutboxEmail(rs.getLong("id"), rs.getString("recipient"), rs.getString("subject"),
                rs.getString("html"), rs.getTimestamp("created_at").toInstant())).list();
    }
}
