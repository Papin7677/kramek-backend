package cz.kramek.order;

/** Carries only the order number; listeners load fresh data themselves. */
public record OrderPlaced(String number) {}
