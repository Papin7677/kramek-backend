package cz.kramek.shipping;

import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Service;

import cz.kramek.order.OrderPacked;
import cz.kramek.order.OrderService;
import cz.kramek.order.OrderView;
import cz.kramek.shipping.internal.PacketaProperties;
import cz.kramek.shipping.internal.ShippingProvider;

@Service
public class ShippingService {
    private static final int BOX_GRAMS = 200;

    private final ShippingProvider provider;
    private final PacketaProperties props;
    private final OrderService orders;
    private final JdbcClient jdbc;

    ShippingService(ShippingProvider provider, PacketaProperties props, OrderService orders, JdbcClient jdbc) {
        this.provider = provider;
        this.props = props;
        this.orders = orders;
        this.jdbc = jdbc;
    }

    public ShippingConfig config() { return new ShippingConfig(props.mode(), props.apiKey()); }

    public List<PickupPoint> points() { return provider.points(); }

    public Optional<PickupPoint> validatePoint(String pointId, String claimedName) {
        return provider.validatePoint(pointId, claimedName);
    }

    public Optional<ShipmentView> shipmentFor(String orderNumber) {
        return jdbc.sql("select packeta_packet_id, barcode, status, created_at from shipment where order_number = ?")
            .param(orderNumber).query((rs, n) -> new ShipmentView(rs.getString("packeta_packet_id"),
                rs.getString("barcode"), rs.getString("status"), rs.getTimestamp("created_at").toInstant())).optional();
    }

    public Optional<byte[]> label(String orderNumber) {
        return shipmentFor(orderNumber).flatMap(s -> provider.label(s.packetId()));
    }

    /**
     * Packing is the moment a parcel needs a label. Running here, after the commit, means a Packeta
     * outage never blocks the admin; the event is retried, and a repeat doesn't create a second packet.
     */
    @ApplicationModuleListener
    void on(OrderPacked event) {
        if (shipmentFor(event.number()).isPresent()) return;
        OrderView order = orders.findByNumber(event.number()).orElseThrow();
        int weight = BOX_GRAMS + order.lines().stream().mapToInt(l -> l.weightGrams() * l.quantity()).sum();
        var packet = provider.createPacket(order, weight);
        jdbc.sql("insert into shipment (order_number, packeta_packet_id, barcode, status) values (?, ?, ?, 'CREATED')")
            .params(order.number(), packet.packetId(), packet.barcode()).update();
    }
}
