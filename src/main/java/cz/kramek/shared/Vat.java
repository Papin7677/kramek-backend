package cz.kramek.shared;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.Map;

public final class Vat {
    private Vat() {}

    /** VAT contained in a VAT-inclusive amount, rounded half-up to a haléř. */
    public static long fromGross(long grossHal, int ratePercent) {
        return BigDecimal.valueOf(grossHal)
            .multiply(BigDecimal.valueOf(ratePercent))
            .divide(BigDecimal.valueOf(100 + ratePercent), 0, RoundingMode.HALF_UP)
            .longValueExact();
    }

    /** Splits an amount in proportion to the weights. The parts always add up to the amount. */
    public static <K> Map<K, Long> allocate(long amountHal, Map<K, Long> weights) {
        long total = weights.values().stream().mapToLong(Long::longValue).sum();
        if (total <= 0) throw new IllegalArgumentException("weights must be positive");
        Map<K, Long> parts = new LinkedHashMap<>();
        long assigned = 0;
        K largest = null;
        for (var e : weights.entrySet()) {
            long part = Math.multiplyExact(amountHal, e.getValue()) / total;
            parts.put(e.getKey(), part);
            assigned += part;
            if (largest == null || e.getValue() > weights.get(largest)) largest = e.getKey();
        }
        parts.merge(largest, amountHal - assigned, Long::sum);   // rounding leftovers go to the biggest share
        return parts;
    }
}
