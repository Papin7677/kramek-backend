package cz.kramek.catalog;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import cz.kramek.catalog.CatalogViews.CategoryView;
import cz.kramek.catalog.CatalogViews.DetailView;
import cz.kramek.catalog.CatalogViews.ProductView;
import cz.kramek.catalog.CatalogViews.SkuView;
import cz.kramek.catalog.internal.Product;
import cz.kramek.catalog.internal.ProductRepository;

@Service
@Transactional(readOnly = true)
public class CatalogService {
    private final ProductRepository products;

    CatalogService(ProductRepository products) {
        this.products = products;
    }

    public List<ProductView> listProducts() {
        return products.findByActiveTrueOrderByNameAsc().stream().map(CatalogService::toView).toList();
    }

    public Optional<ProductView> findProduct(String slug) {
        return products.findBySlugAndActiveTrue(slug).map(CatalogService::toView);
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
