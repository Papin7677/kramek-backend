package cz.kramek.order.internal;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface OrderRepository extends JpaRepository<Order, Long> {

    Optional<Order> findByNumber(String number);

    Optional<Order> findByPublicToken(UUID publicToken);

    Optional<Order> findByCheckoutKey(UUID checkoutKey);
}
