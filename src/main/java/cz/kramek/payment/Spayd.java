package cz.kramek.payment;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.util.Locale;

/** Builds the text inside a Czech QR Platba code (https://qr-platba.cz, format SPAYD 1.0). */
public final class Spayd {
    private Spayd() {}

    public static String forPayment(String iban, long amountHal, String variableSymbol, String payee, String message) {
        if (!variableSymbol.matches("\\d{1,10}")) throw new IllegalArgumentException("VS must be 1-10 digits");
        return String.join("*",
            "SPD", "1.0",
            "ACC:" + iban,
            "AM:" + BigDecimal.valueOf(amountHal, 2).toPlainString(),
            "CC:CZK",
            "X-VS:" + variableSymbol,
            "RN:" + clean(payee, 35),
            "MSG:" + clean(message, 60));
    }

    /** Uppercase without accents keeps the code small; '*' separates fields, so it must be escaped. */
    static String clean(String text, int max) {
        String plain = Normalizer.normalize(text, Normalizer.Form.NFD)
            .replaceAll("\\p{M}", "")
            .toUpperCase(Locale.ROOT);
        // Cut first, escape second: cutting afterwards could split "%2A" in half.
        String cut = plain.length() <= max ? plain : plain.substring(0, max);
        while (cut.replace("*", "%2A").length() > max) cut = cut.substring(0, cut.length() - 1);
        return cut.replace("*", "%2A");
    }
}
