package cz.kramek.catalog;

/** What other modules (cart, checkout) may know about a SKU, without touching catalogue internals. */
public record SkuInfo(long id, String code, String productName, String skuName, long priceGrossHal,
                      int vatRate, int weightGrams, int available) {}
