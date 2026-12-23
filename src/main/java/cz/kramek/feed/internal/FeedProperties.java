package cz.kramek.feed.internal;

import java.nio.file.Path;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("kramek.feed")
public record FeedProperties(Path file, String deliveryId, int deliveryDays) {}
