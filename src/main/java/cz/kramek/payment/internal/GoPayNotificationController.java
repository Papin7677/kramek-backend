package cz.kramek.payment.internal;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import cz.kramek.payment.PaymentService;

/** GoPay calls this when a payment changes. It carries only an id; the state is always read from GoPay. */
@RestController
class GoPayNotificationController {
    private final PaymentService payments;

    GoPayNotificationController(PaymentService payments) { this.payments = payments; }

    @GetMapping("/api/payments/gopay/notify")
    ResponseEntity<Void> gopayNotify(@RequestParam("id") long goPayId) {
        payments.syncFromGoPay(goPayId);
        return ResponseEntity.ok().build();        // only after the commit
    }
}
