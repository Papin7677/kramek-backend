package cz.kramek.order;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.Set;
import java.util.stream.Stream;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class OrderStatusTest {

    static Stream<Arguments> allPairs() {
        var allowed = Set.of(
            "PENDING_PAYMENT>PAID", "PENDING_PAYMENT>CANCELLED", "PENDING_PAYMENT>EXPIRED",
            "EXPIRED>PAID", "PAID>PACKED", "PAID>CANCELLED", "PACKED>SHIPPED", "SHIPPED>DELIVERED");
        return Arrays.stream(OrderStatus.values()).flatMap(from -> Arrays.stream(OrderStatus.values())
            .map(to -> Arguments.of(from, to, allowed.contains(from + ">" + to))));
    }

    @ParameterizedTest(name = "{0} -> {1} allowed: {2}")
    @MethodSource("allPairs")
    void onlyListedTransitionsAreAllowed(OrderStatus from, OrderStatus to, boolean expected) {
        assertThat(from.canMoveTo(to)).isEqualTo(expected);
    }
}
