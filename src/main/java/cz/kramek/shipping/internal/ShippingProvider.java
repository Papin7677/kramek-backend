package cz.kramek.shipping.internal;

import java.util.List;
import java.util.Optional;

import cz.kramek.order.OrderView;
import cz.kramek.shipping.PickupPoint;

/** The carrier. Packeta issues credentials only to businesses, so there is a mock and a live version. */
public interface ShippingProvider {
    record CreatedPacket(String packetId, String barcode) {}

    /** Points to choose from without the carrier's own widget; empty in live mode. */
    List<PickupPoint> points();

    /** The real point behind an id sent by a browser, or empty if there is none. */
    Optional<PickupPoint> validatePoint(String pointId, String claimedName);

    CreatedPacket createPacket(OrderView order, int weightGrams);

    Optional<byte[]> label(String packetId);
}
