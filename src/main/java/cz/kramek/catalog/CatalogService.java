package cz.kramek.catalog;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import cz.kramek.catalog.CatalogViews.CategoryView;
import cz.kramek.catalog.CatalogViews.DetailView;
import cz.kramek.catalog.CatalogViews.ProductView;
import cz.kramek.catalog.CatalogViews.SkuView;
import cz.kramek.catalog.internal.Product;
import cz.kramek.catalog.internal.ProductRepository;
import cz.kramek.catalog.internal.Sku;
import cz.kramek.catalog.internal.SkuRepository;

@Service
@Transactional(readOnly = true)
public class CatalogService {
    private final ProductRepository products;
    private final SkuRepository skus;

    CatalogService(ProductRepository products, SkuRepository skus) {
        this.products = products;
        this.skus = skus;
    }

    public List<ProductView> listProducts() {
        return products.findByActiveTrueOrderByNameAsc().stream().map(CatalogService::toView).toList();
    }

    public Optional<ProductView> findProduct(String slug) {
        return products.findBySlugAndActiveTrue(slug).map(CatalogService::toView);
    }

    /** Price, VAT rate and stock for the given SKUs, keyed by SKU id. Unknown ids are left out. */
    public Map<Long, SkuInfo> skuInfo(Collection<Long> skuIds) {
        if (skuIds.isEmpty()) return Map.of();
        return skus.findAllByIdIn(skuIds).stream().collect(Collectors.toMap(Sku::getId, s -> new SkuInfo(
            s.getId(), s.getCode(), s.getProduct().getName(), s.getName(), s.getPriceGrossHal(),
            s.getProduct().getVatRate(), s.getWeightGrams(), s.available())));
    }

    // Built inside the transaction, so no lazy relation is touched after it ends.
    private static ProductView toView(Product p) {
        return new ProductView(
            p.getSlug(), p.getName(), p.getDescription(), p.getImageUrl(),
            new CategoryView(p.getCategory().getSlug(), p.getCategory().getName()),
            p.getVatRate(), p.isFeatured(),
            p.getDetails().stream().map(d -> new DetailView(d.label(), d.value())).toList(),
            p.getSkus().stream()
                .map(s -> new SkuView(s.getId(), s.getCode(), s.getName(), s.getPriceGrossHal(), s.getNetGrams(), s.available()))
                .toList());
    }
}
