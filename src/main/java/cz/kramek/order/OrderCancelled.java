package cz.kramek.order;

/** Carries only the order number; listeners load fresh data themselves. */
public record OrderCancelled(String number, boolean wasPaid) {}
