package cz.kramek.catalog.internal;

import java.util.ArrayList;
import java.util.List;

import org.hibernate.annotations.BatchSize;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.OrderColumn;

@Entity
public class Product {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String slug;
    private String name;
    private String description;
    private String imageUrl;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Category category;
    private int vatRate;
    private boolean featured;
    private boolean active;
    @OneToMany(mappedBy = "product")
    @OrderBy("priceGrossHal")
    private List<Sku> skus = new ArrayList<>();
    @ElementCollection
    @CollectionTable(name = "product_detail", joinColumns = @JoinColumn(name = "product_id"))
    @OrderColumn(name = "position")
    @BatchSize(size = 50)                         // one extra query for all listed products, not one each
    private List<Detail> details = new ArrayList<>();

    protected Product() {}
    public String getSlug() { return slug; }
    public String getName() { return name; }
    public String getDescription() { return description; }
    public String getImageUrl() { return imageUrl; }
    public Category getCategory() { return category; }
    public int getVatRate() { return vatRate; }
    public boolean isFeatured() { return featured; }
    public List<Sku> getSkus() { return skus; }
    public List<Detail> getDetails() { return details; }
}
