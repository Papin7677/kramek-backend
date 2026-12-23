package cz.kramek.shipping;

/** What the checkout page needs to show the right picker. The widget key is public by design. */
public record ShippingConfig(String mode, String widgetApiKey) {}
