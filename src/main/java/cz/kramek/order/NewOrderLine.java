package cz.kramek.order;

/** One priced line, frozen at checkout. Amounts in haléře. */
public record NewOrderLine(long skuId, String skuCode, String name, long unitPriceGrossHal,
                           int quantity, int vatRate, long lineGrossHal, long lineVatHal, int weightGrams) {}
