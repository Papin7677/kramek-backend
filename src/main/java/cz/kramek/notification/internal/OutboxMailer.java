package cz.kramek.notification.internal;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import cz.kramek.notification.Mailer;
import cz.kramek.notification.Outbox;

/** A public form that emails any typed-in address is a spam relay, so the demo only stores emails. */
@Component
@Profile("demo")
class OutboxMailer implements Mailer {
    private final Outbox outbox;

    OutboxMailer(Outbox outbox) { this.outbox = outbox; }

    @Override
    public void send(String to, String subject, String html) { outbox.store(to, subject, html); }
}
