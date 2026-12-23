package cz.kramek.shipping.internal;

import java.net.URI;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("kramek.packeta")
public record PacketaProperties(String mode, String apiKey, String apiPassword, URI apiUrl, URI validateUrl,
                                String senderLabel, String homeCarrierId) {}
