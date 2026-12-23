package cz.kramek.payment;

import cz.kramek.order.OrderView;

/**
 * What the customer's order page shows. bankTransfer is present only while a transfer is awaited;
 * canPay is true when an unpaid card order can be sent to the gateway again.
 */
public record CustomerOrder(OrderView order, BankTransfer bankTransfer, boolean canPay) {
    public record BankTransfer(String accountNumber, long amountHal, String variableSymbol) {}
}
