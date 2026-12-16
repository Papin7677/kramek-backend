package cz.kramek.order.internal;

import java.time.Instant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import cz.kramek.order.OrderService;

/** Every minute, expires unpaid orders whose reservation ran out. One transaction per order. */
@Component
class OrderExpiryJob {
    private static final Logger log = LoggerFactory.getLogger(OrderExpiryJob.class);
    private static final int BATCH = 100;

    private final OrderRepository orders;
    private final OrderService service;

    OrderExpiryJob(OrderRepository orders, OrderService service) {
        this.orders = orders;
        this.service = service;
    }

    // Deliberately not @Transactional: one failing order must not roll back the others.
    @Scheduled(fixedDelayString = "PT1M")
    void expireOverdueOrders() {
        for (long id : orders.findOverdueIds(Instant.now(), BATCH)) {
            try {
                service.expire(id);
            } catch (OptimisticLockingFailureException e) {
                log.info("Order {} changed while expiring; will retry next run", id);
            }
        }
    }
}
