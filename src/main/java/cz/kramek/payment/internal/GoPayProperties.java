package cz.kramek.payment.internal;

import java.net.URI;
import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("kramek.gopay")
public record GoPayProperties(URI baseUrl, long goid, String clientId, String clientSecret,
                              Duration connectTimeout, Duration readTimeout) {}
