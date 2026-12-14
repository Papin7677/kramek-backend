package cz.kramek.catalog;

import java.util.List;

/**
 * The records other modules and the API may use. The storefront lists full
 * products (it groups by category, shows sizes and the featured coffee), so the
 * list and detail endpoints share {@link ProductView}.
 */
public final class CatalogViews {
    private CatalogViews() {}

    public record CategoryView(String slug, String name) {}

    public record DetailView(String label, String value) {}

    public record SkuView(long id, String code, String name, long priceGrossHal, Integer netGrams, int available) {}

    public record ProductView(String slug, String name, String description, String imageUrl,
                              CategoryView category, int vatRate, boolean featured,
                              List<DetailView> details, List<SkuView> skus) {}
}
