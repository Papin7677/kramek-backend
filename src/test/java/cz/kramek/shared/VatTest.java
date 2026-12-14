package cz.kramek.shared;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class VatTest {

    @ParameterizedTest
    @CsvSource({
        "12100, 21, 2100",   // 121 Kč incl. 21 % VAT contains exactly 21 Kč
        "28900, 12, 3096",   // 289 Kč coffee: 3096.43 haléřů rounds down
        "1, 21, 0",          // a single haléř carries no VAT after rounding
        "0, 12, 0"
    })
    void extractsVatFromGrossAmount(long gross, int rate, long expectedVat) {
        assertThat(Vat.fromGross(gross, rate)).isEqualTo(expectedVat);
    }

    @Test
    void allocationAlwaysAddsUpToTheAmount() {
        var parts = Vat.allocate(7900, Map.of(12, 28900L, 21, 189000L));
        assertThat(parts.values().stream().mapToLong(Long::longValue).sum()).isEqualTo(7900);
        assertThat(parts.get(21)).isGreaterThan(parts.get(12));
    }

    @Test
    void moneyThrowsInsteadOfOverflowing() {
        assertThatThrownBy(() -> new Money(Long.MAX_VALUE).plus(new Money(1)))
            .isInstanceOf(ArithmeticException.class);
        assertThat(new Money(28900).times(2).plus(new Money(100))).isEqualTo(new Money(57900));
    }
}
