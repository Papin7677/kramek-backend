package cz.kramek.catalog.internal;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;

@Entity
public class Category {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String slug;
    private String name;
    @ManyToOne(fetch = FetchType.LAZY)
    private Category parent;

    protected Category() {}                       // JPA needs a no-argument constructor
    public String getSlug() { return slug; }
    public String getName() { return name; }
}
