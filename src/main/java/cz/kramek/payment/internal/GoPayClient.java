package cz.kramek.payment.internal;

import java.net.http.HttpClient;
import java.time.Instant;

import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/** The four GoPay calls the shop needs. Every call has a timeout, so a hanging GoPay can't hold our threads. */
@Component
public class GoPayClient {
    @JsonIgnoreProperties(ignoreUnknown = true)
    record TokenResponse(@JsonProperty("access_token") String accessToken, @JsonProperty("expires_in") long expiresIn) {}

    private final RestClient http;
    private final GoPayProperties props;
    private String token;
    private Instant tokenExpires = Instant.MIN;

    GoPayClient(RestClient.Builder builder, GoPayProperties props) {
        this.props = props;
        // HTTP/1.1: over plain http (WireMock) the JDK would try an HTTP/2 upgrade that breaks POST bodies.
        var jdk = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(props.connectTimeout()).build();
        var factory = new JdkClientHttpRequestFactory(jdk);
        factory.setReadTimeout(props.readTimeout());
        this.http = builder.baseUrl(props.baseUrl().toString()).requestFactory(factory).build();
    }

    /** Tokens last 30 minutes; keep one and renew it two minutes early. */
    private synchronized String bearer() {
        if (token == null || Instant.now().isAfter(tokenExpires.minusSeconds(120))) {
            var form = new LinkedMultiValueMap<String, String>();
            form.add("grant_type", "client_credentials");
            form.add("scope", "payment-all");
            TokenResponse r = http.post().uri("/oauth2/token")
                .headers(h -> h.setBasicAuth(props.clientId(), props.clientSecret()))
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .accept(MediaType.APPLICATION_JSON)
                .body(form)
                .retrieve().body(TokenResponse.class);
            token = r.accessToken();
            tokenExpires = Instant.now().plusSeconds(r.expiresIn());
        }
        return token;
    }

    public GoPayPayment create(CreatePayment request) {
        String bearer = bearer();
        return http.post().uri("/payments/payment")
            .headers(h -> h.setBearerAuth(bearer))
            .contentType(MediaType.APPLICATION_JSON)
            .accept(MediaType.APPLICATION_JSON)
            .body(request)
            .retrieve().body(GoPayPayment.class);
    }

    public GoPayPayment status(long id) {
        String bearer = bearer();
        return http.get().uri("/payments/payment/{id}", id)
            .headers(h -> h.setBearerAuth(bearer))
            .accept(MediaType.APPLICATION_JSON)
            .retrieve().body(GoPayPayment.class);
    }

    public void refund(long id, long amountHal) {
        String bearer = bearer();
        var form = new LinkedMultiValueMap<String, String>();
        form.add("amount", Long.toString(amountHal));
        http.post().uri("/payments/payment/{id}/refund", id)
            .headers(h -> h.setBearerAuth(bearer))
            .contentType(MediaType.APPLICATION_FORM_URLENCODED)
            .accept(MediaType.APPLICATION_JSON)
            .body(form)
            .retrieve().toBodilessEntity();
    }
}
