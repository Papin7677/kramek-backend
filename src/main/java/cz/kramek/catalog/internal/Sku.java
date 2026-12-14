package cz.kramek.catalog.internal;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;

@Entity
public class Sku {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Product product;
    private String code;
    private String name;
    private String ean;
    private long priceGrossHal;
    private Integer netGrams;                     // null for goods not sold by weight
    private int weightGrams;
    private int stockOnHand;
    private int stockReserved;

    protected Sku() {}
    public int available() { return stockOnHand - stockReserved; }
    public Long getId() { return id; }
    public Product getProduct() { return product; }
    public String getCode() { return code; }
    public String getName() { return name; }
    public String getEan() { return ean; }
    public long getPriceGrossHal() { return priceGrossHal; }
    public Integer getNetGrams() { return netGrams; }
    public int getWeightGrams() { return weightGrams; }
}
