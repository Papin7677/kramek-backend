package cz.kramek.notification.internal;

import java.text.NumberFormat;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;

import cz.kramek.KramekProperties;
import cz.kramek.notification.Mailer;
import cz.kramek.order.OrderPaid;
import cz.kramek.order.OrderPlaced;
import cz.kramek.order.OrderService;
import cz.kramek.order.OrderShipped;
import cz.kramek.order.OrderView;

/**
 * Emails the customer when an order changes. Each listener runs after the order's transaction has
 * committed, so a rolled-back order never sends anything; failed ones stay in event_publication.
 */
@Component
class OrderEmails {
    private static final Locale CZECH = Locale.forLanguageTag("cs-CZ");
    private static final DateTimeFormatter DEADLINE =
        DateTimeFormatter.ofPattern("d. M. yyyy H:mm", CZECH).withZone(ZoneId.of("Europe/Prague"));

    private final OrderService orders;
    private final TemplateEngine templates;
    private final Mailer mailer;
    private final KramekProperties props;

    OrderEmails(OrderService orders, TemplateEngine templates, Mailer mailer, KramekProperties props) {
        this.orders = orders;
        this.templates = templates;
        this.mailer = mailer;
        this.props = props;
    }

    @ApplicationModuleListener
    void on(OrderPlaced event) { send(event.number(), "přijata", "mail/order-placed"); }

    @ApplicationModuleListener
    void on(OrderPaid event) { send(event.number(), "zaplacena", "mail/order-paid"); }

    @ApplicationModuleListener
    void on(OrderShipped event) { send(event.number(), "odeslána", "mail/order-shipped"); }

    private void send(String number, String what, String template) {
        OrderView order = orders.findByNumber(number).orElseThrow();
        var ctx = new Context(CZECH);
        ctx.setVariable("order", order);
        ctx.setVariable("money", new Money(NumberFormat.getCurrencyInstance(CZECH)));
        ctx.setVariable("deadline", DEADLINE.format(order.reservedUntil()));
        ctx.setVariable("link", props.publicBaseUrl() + "/objednavka/" + order.token());
        mailer.send(order.email(), "Objednávka " + number + " " + what, templates.process(template, ctx));
    }

    /** Formats haléře in templates: ${money.czk(order.totalGrossHal)}. */
    public record Money(NumberFormat format) {
        public String czk(long hal) { return format.format(hal / 100.0); }
    }
}
