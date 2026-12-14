package cz.kramek.catalog.internal;

import jakarta.persistence.Embeddable;

/** One label/value fact of a product, a row of the product_detail table. */
@Embeddable
public record Detail(String label, String value) {}
