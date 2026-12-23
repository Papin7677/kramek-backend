package cz.kramek.payment.internal;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/** A payment as GoPay describes it. Unknown fields are ignored, so new ones don't break us. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record GoPayPayment(long id, String state, long amount, String currency,
                           @JsonProperty("order_number") String orderNumber,
                           @JsonProperty("gw_url") String gwUrl) {}
