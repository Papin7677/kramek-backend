package cz.kramek.shipping;

import java.time.Instant;

public record ShipmentView(String packetId, String barcode, String status, Instant createdAt) {}
