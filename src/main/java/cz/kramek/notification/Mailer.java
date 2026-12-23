package cz.kramek.notification;

/** Sends one email. An interface, so the public demo can store emails instead of sending them. */
public interface Mailer {
    void send(String to, String subject, String html);
}
