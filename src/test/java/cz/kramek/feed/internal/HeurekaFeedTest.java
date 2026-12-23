package cz.kramek.feed.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;

import javax.xml.parsers.DocumentBuilderFactory;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.w3c.dom.Element;

import cz.kramek.TestcontainersConfiguration;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("dev")
class HeurekaFeedTest {
    @Autowired HeurekaFeedWriter writer;
    @Autowired FeedProperties props;
    @Autowired MockMvcTester mvc;

    @Test
    void everyItemHasWhatHeurekaRequires() throws Exception {
        writer.rebuild();
        var doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(props.file().toFile());
        var items = doc.getElementsByTagName("SHOPITEM");
        assertThat(items.getLength()).isEqualTo(6);                              // the six demo SKUs
        var ids = new HashSet<String>();
        for (int i = 0; i < items.getLength(); i++) {
            Element item = (Element) items.item(i);
            for (String tag : new String[] {"ITEM_ID", "PRODUCTNAME", "URL", "IMGURL", "PRICE_VAT", "CATEGORYTEXT",
                                            "DELIVERY_DATE", "DELIVERY_ID", "DELIVERY_PRICE"}) {
                assertThat(text(item, tag)).as(tag).isNotBlank();
            }
            assertThat(text(item, "ITEM_ID")).hasSizeLessThanOrEqualTo(36);
            assertThat(ids.add(text(item, "ITEM_ID"))).isTrue();
            assertThat(text(item, "CATEGORYTEXT")).startsWith("Heureka.cz | ");
            assertThat(text(item, "URL")).startsWith("http");
        }
        assertThat(mvc.get().uri("/feeds/heureka.xml")).hasStatusOk().bodyText()
            .contains("<PRICE_VAT>289</PRICE_VAT>", "Mlýnky na kávu", "<DELIVERY_PRICE>79</DELIVERY_PRICE>", "<DELIVERY_PRICE>0</DELIVERY_PRICE>");
    }

    private static String text(Element item, String tag) {
        return item.getElementsByTagName(tag).item(0).getTextContent();
    }
}
