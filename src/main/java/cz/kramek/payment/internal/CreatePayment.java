package cz.kramek.payment.internal;

import com.fasterxml.jackson.annotation.JsonProperty;

/** The request that opens a payment at GoPay. The amount is in haléře, exactly like our database. */
public record CreatePayment(Payer payer, Target target, long amount, String currency,
                            @JsonProperty("order_number") String orderNumber,
                            @JsonProperty("order_description") String orderDescription,
                            Callback callback, String lang) {
    public record Payer(Contact contact) {}
    public record Contact(String email) {}
    public record Target(String type, long goid) {}
    public record Callback(@JsonProperty("return_url") String returnUrl,
                           @JsonProperty("notification_url") String notificationUrl) {}
}
