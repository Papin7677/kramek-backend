package cz.kramek.order.internal;

import cz.kramek.order.NewOrderLine;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;

/** A line as it was sold: price, name and VAT are copied, so later catalogue changes don't rewrite history. */
@Entity
public class OrderLine {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Order order;
    private long skuId;
    private String skuCode;
    private String name;
    private long unitPriceGrossHal;
    private int quantity;
    private int vatRate;
    private long lineGrossHal;
    private long lineVatHal;
    private int weightGrams;

    protected OrderLine() {}

    OrderLine(Order order, NewOrderLine l) {
        this.order = order;
        this.skuId = l.skuId();
        this.skuCode = l.skuCode();
        this.name = l.name();
        this.unitPriceGrossHal = l.unitPriceGrossHal();
        this.quantity = l.quantity();
        this.vatRate = l.vatRate();
        this.lineGrossHal = l.lineGrossHal();
        this.lineVatHal = l.lineVatHal();
        this.weightGrams = l.weightGrams();
    }

    public long getSkuId() { return skuId; }
    public String getSkuCode() { return skuCode; }
    public String getName() { return name; }
    public long getUnitPriceGrossHal() { return unitPriceGrossHal; }
    public int getQuantity() { return quantity; }
    public int getVatRate() { return vatRate; }
    public long getLineGrossHal() { return lineGrossHal; }
    public long getLineVatHal() { return lineVatHal; }
    public int getWeightGrams() { return weightGrams; }
}
