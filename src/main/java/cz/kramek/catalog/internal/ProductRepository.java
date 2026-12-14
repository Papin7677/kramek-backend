package cz.kramek.catalog.internal;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProductRepository extends JpaRepository<Product, Long> {

    // Details are not in the graph: fetching two collections in one join multiplies
    // the rows (2 SKUs x 3 details = 6 SKUs). Product loads them with @BatchSize instead.
    @EntityGraph(attributePaths = {"skus", "category"})
    List<Product> findByActiveTrueOrderByNameAsc();

    @EntityGraph(attributePaths = {"skus", "category"})
    Optional<Product> findBySlugAndActiveTrue(String slug);
}
