package cz.kramek.shipping.internal;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import cz.kramek.shipping.PickupPoint;
import cz.kramek.shipping.ShippingConfig;
import cz.kramek.shipping.ShippingService;

@RestController
@RequestMapping("/api/shipping")
class ShippingController {
    private final ShippingService shipping;

    ShippingController(ShippingService shipping) { this.shipping = shipping; }

    @GetMapping("/config")
    ShippingConfig config() { return shipping.config(); }

    @GetMapping("/points")
    List<PickupPoint> points() { return shipping.points(); }
}
