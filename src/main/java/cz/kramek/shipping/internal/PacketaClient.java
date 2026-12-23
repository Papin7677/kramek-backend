package cz.kramek.shipping.internal;

import java.io.ByteArrayInputStream;
import java.io.StringWriter;
import java.math.BigDecimal;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.stream.XMLOutputFactory;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamWriter;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.w3c.dom.Document;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import cz.kramek.order.OrderView;
import cz.kramek.order.ShippingMethod;
import cz.kramek.shipping.PickupPoint;

/** Packeta's XML API. Written against its documentation; needs a business account to run for real. */
@Component
@ConditionalOnProperty(name = "kramek.packeta.mode", havingValue = "live")
class PacketaClient implements ShippingProvider {
    private static final Pattern STREET = Pattern.compile("^(.*\\S)\\s+(\\d\\S*)$");      // "Letenská 1/12a"

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Validation(boolean isValid) {}

    @FunctionalInterface
    private interface Body { void write(XMLStreamWriter w) throws XMLStreamException; }

    private final RestClient http;
    private final PacketaProperties props;

    PacketaClient(RestClient.Builder builder, PacketaProperties props) {
        if (props.apiPassword().isBlank() || props.apiKey().isBlank()) {
            throw new IllegalStateException("PACKETA_MODE=live needs PACKETA_API_KEY and PACKETA_API_PASSWORD");
        }
        this.props = props;
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1).connectTimeout(Duration.ofSeconds(3)).build());
        factory.setReadTimeout(Duration.ofSeconds(10));
        this.http = builder.requestFactory(factory).build();
    }

    @Override public List<PickupPoint> points() { return List.of(); }        // the widget lists them

    @Override public Optional<PickupPoint> validatePoint(String id, String claimedName) {
        Validation v = http.post().uri(props.validateUrl()).contentType(MediaType.APPLICATION_JSON)
            .accept(MediaType.APPLICATION_JSON)
            .body(Map.of("apiKey", props.apiKey(), "point", Map.of("id", id)))
            .retrieve().body(Validation.class);
        if (v == null || !v.isValid()) return Optional.empty();
        String name = claimedName == null || claimedName.isBlank() ? "Výdejní místo " + id : claimedName;
        return Optional.of(new PickupPoint(id, name, null, null, null));
    }

    @Override public CreatedPacket createPacket(OrderView o, int weightGrams) {
        Document answer = call("createPacket", w -> {
            w.writeStartElement("packetAttributes");
            element(w, "number", o.number());
            element(w, "name", o.firstName());
            element(w, "surname", o.lastName());
            element(w, "email", o.email());
            element(w, "phone", o.phone().replace(" ", ""));
            if (o.shippingMethod() == ShippingMethod.PACKETA_PICKUP) {
                element(w, "addressId", o.packetaPointId());
            } else {
                Matcher m = STREET.matcher(o.street().strip());
                element(w, "addressId", props.homeCarrierId());
                element(w, "street", m.matches() ? m.group(1) : o.street());
                element(w, "houseNumber", m.matches() ? m.group(2) : "");
                element(w, "city", o.city());
                element(w, "zip", o.zip().replace(" ", ""));
            }
            element(w, "value", BigDecimal.valueOf(o.totalGrossHal(), 2).toPlainString());
            element(w, "currency", "CZK");
            element(w, "weight", BigDecimal.valueOf(weightGrams, 3).toPlainString());    // kilograms
            element(w, "eshop", props.senderLabel());
            w.writeEndElement();
        });
        return new CreatedPacket(text(answer, "id"), text(answer, "barcode"));     // ids stay strings, as Packeta advises
    }

    @Override public Optional<byte[]> label(String packetId) {
        Document answer = call("packetLabelPdf", w -> {
            element(w, "packetId", packetId);
            element(w, "format", "A6 on A6");
            element(w, "offset", "0");
        });
        return Optional.of(Base64.getMimeDecoder().decode(text(answer, "result")));
    }

    private Document call(String method, Body body) {
        // Bytes, not strings: Spring would send and read text/xml as ISO-8859-1 and garble Czech names.
        byte[] answer = http.post().uri(props.apiUrl()).contentType(new MediaType("text", "xml", StandardCharsets.UTF_8))
            .body(xml(method, body).getBytes(StandardCharsets.UTF_8)).retrieve().body(byte[].class);
        Document doc = parse(answer);
        if (!"ok".equals(text(doc, "status"))) {
            throw new IllegalStateException("Packeta refused " + method + ": " + text(doc, "fault") + " " + text(doc, "string"));
        }
        return doc;
    }

    /** A real XML writer: a customer named O'Brien & Syn can't break the request. */
    private String xml(String method, Body body) {
        try {
            var out = new StringWriter();
            XMLStreamWriter w = XMLOutputFactory.newFactory().createXMLStreamWriter(out);
            w.writeStartElement(method);
            element(w, "apiPassword", props.apiPassword());
            body.write(w);
            w.writeEndElement();
            w.close();
            return out.toString();
        } catch (XMLStreamException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Document parse(byte[] xml) {
        try {
            var factory = DocumentBuilderFactory.newInstance();
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            return factory.newDocumentBuilder().parse(new ByteArrayInputStream(xml));
        } catch (Exception e) {
            throw new IllegalStateException("Unreadable answer from Packeta", e);
        }
    }

    private static String text(Document doc, String tag) {
        var nodes = doc.getElementsByTagName(tag);
        return nodes.getLength() == 0 ? "" : nodes.item(0).getTextContent().strip();
    }

    private static void element(XMLStreamWriter w, String name, String value) throws XMLStreamException {
        w.writeStartElement(name);
        w.writeCharacters(value);
        w.writeEndElement();
    }
}
