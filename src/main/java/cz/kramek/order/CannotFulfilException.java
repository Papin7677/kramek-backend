package cz.kramek.order;

/** Money arrived for an order that can no longer be delivered. The payment module refunds it. */
public class CannotFulfilException extends RuntimeException {
    public CannotFulfilException(String number, String why) {
        super("Order " + number + " can't be fulfilled: " + why);
    }
}
