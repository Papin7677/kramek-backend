package cz.kramek.order.internal;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface StockReservationRepository extends JpaRepository<StockReservation, Long> {

    @Query("""
        select r from StockReservation r
         where r.order.id = :orderId and r.releasedAt is null and r.consumedAt is null
         order by r.skuId
        """)
    List<StockReservation> findOpenByOrderId(@Param("orderId") long orderId);
}
