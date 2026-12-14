package cz.kramek.catalog.internal;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import cz.kramek.catalog.CatalogService;
import cz.kramek.catalog.CatalogViews.ProductView;

@RestController
@RequestMapping("/api/products")
class ProductController {
    private final CatalogService catalog;

    ProductController(CatalogService catalog) {
        this.catalog = catalog;
    }

    @GetMapping
    List<ProductView> list() {
        return catalog.listProducts();
    }

    @GetMapping("/{slug}")
    ProductView detail(@PathVariable String slug) {
        return catalog.findProduct(slug)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Product not found"));
    }
}
