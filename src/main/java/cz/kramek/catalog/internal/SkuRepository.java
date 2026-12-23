package cz.kramek.catalog.internal;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SkuRepository extends JpaRepository<Sku, Long> {

    @EntityGraph(attributePaths = "product")
    List<Sku> findAllByIdIn(Collection<Long> ids);

    // Each method below checks and changes stock in ONE statement. PostgreSQL locks the row while
    // it updates it, so a second buyer waits, re-reads the row and sees the reduced stock.
    // 1 row changed = done; 0 rows = the condition failed.

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = """
        update sku set stock_reserved = stock_reserved + :qty
         where id = :id and stock_on_hand - stock_reserved >= :qty
        """, nativeQuery = true)
    int tryReserve(@Param("id") long id, @Param("qty") int qty);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = """
        update sku set stock_reserved = stock_reserved - :qty
         where id = :id and stock_reserved >= :qty
        """, nativeQuery = true)
    int release(@Param("id") long id, @Param("qty") int qty);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = """
        update sku set stock_on_hand = stock_on_hand - :qty, stock_reserved = stock_reserved - :qty
         where id = :id and stock_reserved >= :qty
        """, nativeQuery = true)
    int consume(@Param("id") long id, @Param("qty") int qty);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "update sku set stock_on_hand = stock_on_hand + :qty where id = :id", nativeQuery = true)
    int restock(@Param("id") long id, @Param("qty") int qty);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "update sku set stock_on_hand = :onHand where id = :id and stock_reserved <= :onHand", nativeQuery = true)
    int setOnHand(@Param("id") long id, @Param("onHand") int onHand);
}
