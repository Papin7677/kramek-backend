package cz.kramek.checkout;

import cz.kramek.order.PaymentMethod;
import cz.kramek.order.ShippingMethod;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** What the checkout form sends: who, where and how to pay. Never prices: the server prices the cart. */
public record CheckoutRequest(
    @NotBlank @Email String email,
    @NotBlank @Pattern(regexp = "^\\+42[01] ?\\d{3} ?\\d{3} ?\\d{3}$") String phone,
    @NotBlank @Size(max = 100) String firstName,
    @NotBlank @Size(max = 100) String lastName,
    @NotNull ShippingMethod shippingMethod,
    String packetaPointId,
    @Size(max = 200) String packetaPointName,
    @Size(max = 200) String street, @Size(max = 100) String city,
    @Pattern(regexp = "^\\d{3} ?\\d{2}$") String zip,
    @NotNull PaymentMethod paymentMethod) {

    @AssertTrue(message = "Pickup point or full address is required")
    boolean isDeliveryComplete() {
        return shippingMethod == ShippingMethod.PACKETA_PICKUP
            ? packetaPointId != null && !packetaPointId.isBlank()
            : street != null && !street.isBlank() && city != null && !city.isBlank() && zip != null;
    }
}
