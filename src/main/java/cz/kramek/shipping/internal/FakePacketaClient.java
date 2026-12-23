package cz.kramek.shipping.internal;

import java.util.List;
import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import cz.kramek.order.OrderView;
import cz.kramek.shipping.PickupPoint;

@Component
@ConditionalOnProperty(name = "kramek.packeta.mode", havingValue = "mock", matchIfMissing = true)
class FakePacketaClient implements ShippingProvider {
    private static final List<PickupPoint> POINTS = List.of(
        new PickupPoint("9001", "Z-BOX Praha 1, Testovací 1", "Testovací 1", "Praha", "110 00"),
        new PickupPoint("9002", "Výdejní místo Karlín, Ukázková 5", "Ukázková 5", "Praha", "186 00"),
        new PickupPoint("9003", "Z-BOX Vinohrady, Demo 12", "Demo 12", "Praha", "120 00"),
        new PickupPoint("9004", "Výdejní místo Smíchov, Vzorová 3", "Vzorová 3", "Praha", "150 00"),
        new PickupPoint("9005", "Z-BOX Holešovice, Fiktivní 8", "Fiktivní 8", "Praha", "170 00"));

    @Override public List<PickupPoint> points() { return POINTS; }

    @Override public Optional<PickupPoint> validatePoint(String id, String claimedName) {
        return POINTS.stream().filter(p -> p.id().equals(id)).findFirst();
    }

    @Override public CreatedPacket createPacket(OrderView order, int weightGrams) {
        return new CreatedPacket("MOCK-" + order.number(), "Z" + order.number());
    }

    @Override public Optional<byte[]> label(String packetId) {
        return Optional.empty();                    // labels exist only in live mode
    }
}
