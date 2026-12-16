package cz.kramek.order.internal;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OrderRepository extends JpaRepository<Order, Long> {

    Optional<Order> findByNumber(String number);

    Optional<Order> findByPublicToken(UUID publicToken);

    Optional<Order> findByCheckoutKey(UUID checkoutKey);

    @Query(value = "select nextval('order_number_seq')", nativeQuery = true)
    long nextOrderSequence();

    // Native SQL: the entity name Order collides with the HQL keyword "order".
    @Query(value = """
        select id from orders
         where status = 'PENDING_PAYMENT' and reserved_until < :now
         order by reserved_until
         limit :max
        """, nativeQuery = true)
    List<Long> findOverdueIds(@Param("now") Instant now, @Param("max") int max);
}
