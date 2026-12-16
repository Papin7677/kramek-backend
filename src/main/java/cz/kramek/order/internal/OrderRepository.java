package cz.kramek.order.internal;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface OrderRepository extends JpaRepository<Order, Long> {

    Optional<Order> findByNumber(String number);

    Optional<Order> findByPublicToken(UUID publicToken);

    Optional<Order> findByCheckoutKey(UUID checkoutKey);

    @Query(value = "select nextval('order_number_seq')", nativeQuery = true)
    long nextOrderSequence();
}
