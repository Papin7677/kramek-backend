package cz.kramek.feed.internal;

import java.io.OutputStream;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.stream.Stream;

import javax.xml.stream.XMLOutputFactory;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamWriter;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import cz.kramek.KramekProperties;
import cz.kramek.checkout.ShippingPrices;
import cz.kramek.order.ShippingMethod;

/** Writes the product feed Heureka reads: streamed row by row, then swapped in as one complete file. */
@Component
class HeurekaFeedWriter {
    record FeedRow(String code, String name, String slug, String description, String imageUrl, long priceGrossHal,
                   String ean, String heurekaCategory) {}

    private final JdbcClient jdbc;
    private final FeedProperties props;
    private final KramekProperties kramek;
    private final ShippingPrices shipping;

    HeurekaFeedWriter(JdbcClient jdbc, FeedProperties props, KramekProperties kramek, ShippingPrices shipping) {
        this.jdbc = jdbc;
        this.props = props;
        this.kramek = kramek;
        this.shipping = shipping;
    }

    @Scheduled(fixedDelayString = "PT1H", initialDelayString = "PT10S")
    void rebuild() throws Exception {
        Path target = props.file();
        Files.createDirectories(target.getParent());
        Path tmp = Files.createTempFile(target.getParent(), "heureka", ".xml");
        try {
            write(tmp);
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    private void write(Path file) throws Exception {
        String base = kramek.publicBaseUrl().toString();
        try (OutputStream out = Files.newOutputStream(file);
             Stream<FeedRow> rows = jdbc.sql("""
                select s.code, p.name || ', ' || s.name as name, p.slug, p.description, p.image_url,
                       s.price_gross_hal, s.ean, coalesce(p.heureka_category, c.heureka_category) as heureka_category
                  from sku s join product p on p.id = s.product_id join category c on c.id = p.category_id
                 where p.active and s.stock_on_hand - s.stock_reserved > 0
                   and coalesce(p.heureka_category, c.heureka_category) is not null
                 order by s.code
                """).query(FeedRow.class).stream()) {
            XMLStreamWriter w = XMLOutputFactory.newFactory().createXMLStreamWriter(out, "UTF-8");
            w.writeStartDocument("UTF-8", "1.0");
            w.writeStartElement("SHOP");
            for (FeedRow r : (Iterable<FeedRow>) rows::iterator) {
                w.writeStartElement("SHOPITEM");
                element(w, "ITEM_ID", r.code());
                element(w, "PRODUCTNAME", r.name());
                element(w, "DESCRIPTION", r.description());
                element(w, "URL", base + "/produkt/" + r.slug());
                element(w, "IMGURL", base + r.imageUrl());
                element(w, "PRICE_VAT", crowns(r.priceGrossHal()));
                element(w, "CATEGORYTEXT", r.heurekaCategory());
                element(w, "DELIVERY_DATE", Integer.toString(props.deliveryDays()));
                if (r.ean() != null) element(w, "EAN", r.ean());
                element(w, "ITEMGROUP_ID", r.slug());
                w.writeStartElement("DELIVERY");
                element(w, "DELIVERY_ID", props.deliveryId());
                element(w, "DELIVERY_PRICE", crowns(shipping.priceFor(ShippingMethod.PACKETA_PICKUP, r.priceGrossHal())));
                w.writeEndElement();
                w.writeEndElement();
            }
            w.writeEndElement();
            w.writeEndDocument();
            w.close();
        }
    }

    private static String crowns(long hal) {
        return BigDecimal.valueOf(hal, 2).stripTrailingZeros().toPlainString();
    }

    private static void element(XMLStreamWriter w, String name, String value) throws XMLStreamException {
        w.writeStartElement(name);
        w.writeCharacters(value);
        w.writeEndElement();
    }
}
