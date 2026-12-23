package cz.kramek.checkout;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import cz.kramek.order.NewOrderLine;

class ShippingVatTest {

    static NewOrderLine line(long gross, int rate) {
        return new NewOrderLine(1, "X", "x", gross, 1, rate, gross, 0, 100);
    }

    @Test
    void freeShippingCarriesNoVat() {
        assertThat(CheckoutService.shippingVat(0, List.of(line(28900, 12)))).isZero();
    }

    @Test
    void singleRateShippingTakesThatRate() {
        assertThat(CheckoutService.shippingVat(11900, List.of(line(28900, 12)))).isEqualTo(1275);
    }

    @Test
    void mixedOrderSplitsShippingByEachRatesShareOfTheGoods() {
        // 289 Kč coffee (12 %) + 1 890 Kč grinder (21 %): shipping 79 Kč splits 1 047 / 6 853 haléřů (the leftover haléř goes to the larger share)
        long vat = CheckoutService.shippingVat(7900, List.of(line(28900, 12), line(189000, 21)));
        assertThat(vat).isEqualTo(112 + 1189);
    }
}
