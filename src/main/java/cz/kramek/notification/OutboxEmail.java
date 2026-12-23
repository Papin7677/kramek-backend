package cz.kramek.notification;

import java.time.Instant;

public record OutboxEmail(long id, String recipient, String subject, String html, Instant createdAt) {}
