package cz.kramek.shipping.internal;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.matchingXPath;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.okXml;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.web.client.RestClient;

import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import com.github.tomakehurst.wiremock.junit5.WireMockExtension;

import cz.kramek.order.OrderStatus;
import cz.kramek.order.OrderView;
import cz.kramek.order.PaymentMethod;
import cz.kramek.order.ShippingMethod;

/** The live client against a stub: it has never talked to the real Packeta, which needs a business account. */
class PacketaClientTest {
    @RegisterExtension
    static WireMockExtension packeta = WireMockExtension.newInstance()
        .options(WireMockConfiguration.wireMockConfig().dynamicPort()).build();

    PacketaClient client;

    @BeforeEach
    void client() {
        client = new PacketaClient(RestClient.builder(), new PacketaProperties("live", "key", "secret",
            URI.create(packeta.baseUrl() + "/api/rest"), URI.create(packeta.baseUrl() + "/validate"), "kramek", "106"));
    }

    static OrderView order(ShippingMethod method) {
        boolean pickup = method == ShippingMethod.PACKETA_PICKUP;
        return new OrderView("2026000009", UUID.randomUUID(), OrderStatus.PACKED, "a@b.cz", "+420 777 123 456",
            "Pat", "O'Brien & Syn", method, pickup ? "9001" : null, null, pickup ? null : "Letenská 12/3a", "Praha", "118 00",
            PaymentMethod.CARD, 28900, 7900, 36800, 3943, Instant.now(), Instant.now(), Instant.now(), List.of());
    }

    static void answer(String xml) { packeta.stubFor(post("/api/rest").willReturn(okXml(xml))); }

    @Test
    void createsAPickupPacketWithEscapedNamesAndWeightInKilograms() {
        answer("<response><status>ok</status><result><id>123</id><barcode>Z123</barcode></result></response>");
        var packet = client.createPacket(order(ShippingMethod.PACKETA_PICKUP), 470);
        assertThat(packet).isEqualTo(new ShippingProvider.CreatedPacket("123", "Z123"));
        packeta.verify(postRequestedFor(urlEqualTo("/api/rest"))
            .withRequestBody(matchingXPath("//surname/text()", equalTo("O'Brien & Syn")))
            .withRequestBody(matchingXPath("//addressId/text()", equalTo("9001")))
            .withRequestBody(matchingXPath("//value/text()", equalTo("368.00")))
            .withRequestBody(matchingXPath("//weight/text()", equalTo("0.470"))));
    }

    @Test
    void homeDeliverySplitsTheHouseNumber() {
        answer("<response><status>ok</status><result><id>124</id><barcode>Z124</barcode></result></response>");
        client.createPacket(order(ShippingMethod.PACKETA_HOME), 470);
        packeta.verify(postRequestedFor(urlEqualTo("/api/rest"))
            .withRequestBody(matchingXPath("//addressId/text()", equalTo("106")))
            .withRequestBody(matchingXPath("//street/text()", equalTo("Letenská")))
            .withRequestBody(matchingXPath("//houseNumber/text()", equalTo("12/3a"))));
    }

    @Test
    void refusalIsAnErrorSoTheEventIsRetried() {
        answer("<response><status>fault</status><fault>PacketAttributesFault</fault><string>Bad phone</string></response>");
        assertThatThrownBy(() -> client.createPacket(order(ShippingMethod.PACKETA_PICKUP), 470))
            .hasMessageContaining("PacketAttributesFault").hasMessageNotContaining("secret");
    }

    @Test
    void labelIsDecodedFromBase64() {
        answer("<response><status>ok</status><result>JVBERg==</result></response>");
        assertThat(client.label("123")).hasValueSatisfying(pdf -> assertThat(new String(pdf)).isEqualTo("%PDF"));
    }

    @Test
    void validatesPointsWithPacketa() {
        packeta.stubFor(post("/validate").willReturn(okJson("{\"isValid\":true,\"errors\":[]}")));
        assertThat(client.validatePoint("77", "Z-BOX 77")).hasValueSatisfying(p -> assertThat(p.name()).isEqualTo("Z-BOX 77"));
        packeta.stubFor(post("/validate").willReturn(okJson("{\"isValid\":false,\"errors\":[{}]}")));
        assertThat(client.validatePoint("78", "x")).isEmpty();
        packeta.stubFor(post("/validate").willReturn(aResponse().withStatus(500)));
        assertThatThrownBy(() -> client.validatePoint("79", "x")).isInstanceOf(RuntimeException.class);
    }

    @Test
    void liveModeWithoutCredentialsRefusesToStart() {
        assertThatThrownBy(() -> new PacketaClient(RestClient.builder(),
            new PacketaProperties("live", "", "", URI.create("http://x"), URI.create("http://x"), "k", "106")))
            .hasMessageContaining("PACKETA_API_PASSWORD");
    }
}
