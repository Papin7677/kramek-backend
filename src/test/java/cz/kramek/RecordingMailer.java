package cz.kramek;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import cz.kramek.notification.Mailer;

/** Keeps emails in memory, so tests need no mail server and can check what would have been sent. */
public class RecordingMailer implements Mailer {
    public record Mail(String to, String subject, String html) {}

    private final List<Mail> sent = new CopyOnWriteArrayList<>();

    @Override
    public void send(String to, String subject, String html) { sent.add(new Mail(to, subject, html)); }

    public List<Mail> about(String orderNumber) {
        return sent.stream().filter(m -> m.subject().contains(orderNumber)).toList();
    }
}
