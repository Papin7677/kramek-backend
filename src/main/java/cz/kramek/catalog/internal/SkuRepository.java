package cz.kramek.catalog.internal;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SkuRepository extends JpaRepository<Sku, Long> {

    @EntityGraph(attributePaths = "product")
    List<Sku> findAllByIdIn(Collection<Long> ids);
}
