package cz.kramek;

import java.net.URI;
import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("kramek")
public record KramekProperties(URI publicBaseUrl, Reservation reservation) {
    public record Reservation(Duration card, Duration bankTransfer) {}
}
