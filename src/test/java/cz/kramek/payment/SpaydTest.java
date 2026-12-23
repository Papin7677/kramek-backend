package cz.kramek.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class SpaydTest {

    @Test
    void buildsStringForBankTransfer() {
        assertThat(Spayd.forPayment("CZ5855000000001265098001", 58900, "2026000123", "Krámek demo", "Objednávka 2026000123"))
            .isEqualTo("SPD*1.0*ACC:CZ5855000000001265098001*AM:589.00*CC:CZK*X-VS:2026000123*RN:KRAMEK DEMO*MSG:OBJEDNAVKA 2026000123");
    }

    @Test
    void escapesStarsAndCutsLongMessages() {
        assertThat(Spayd.clean("a*b", 60)).isEqualTo("A%2AB");
        assertThat(Spayd.clean("x".repeat(80), 60)).hasSize(60);
        assertThat(Spayd.clean("x".repeat(59) + "*", 60)).isEqualTo("X".repeat(59));   // never half an escape
    }

    @Test
    void rejectsVariableSymbolsBanksWouldRefuse() {
        assertThatThrownBy(() -> Spayd.forPayment("CZ58", 1, "12345678901", "x", "y"))
            .isInstanceOf(IllegalArgumentException.class);
    }
}
