package com.baiaaquarios.model;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Entity
@Table(name = "products")
@Data
@NoArgsConstructor
public class Product {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    @Column(length = 20)
    private String barcode;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "category_id")
    private Category category;

    private Integer stockQuantity;

    @Column(precision = 10, scale = 2)
    private BigDecimal ourPrice;

    @Column(updatable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    private LocalDateTime updatedAt;

    @OneToMany(mappedBy = "product", cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    private List<CompetitorPrice> competitorPrices;

    @PreUpdate
    public void preUpdate() {
        this.updatedAt = LocalDateTime.now();
    }

    // Calcula o menor preco do concorrente
    @Transient
    public BigDecimal getLowestCompetitorPrice() {
        if (competitorPrices == null || competitorPrices.isEmpty()) return null;
        return competitorPrices.stream()
            .filter(cp -> cp.getPrice() != null)
            .map(CompetitorPrice::getPrice)
            .min(BigDecimal::compareTo)
            .orElse(null);
    }

    // Retorna status de competitividade
    @Transient
    public String getPriceStatus() {
        if (ourPrice == null) return "SEM_PRECO";
        BigDecimal lowest = getLowestCompetitorPrice();
        if (lowest == null) return "SEM_REFERENCIA";
        int cmp = ourPrice.compareTo(lowest);
        if (cmp < 0) return "COMPETITIVO";
        if (cmp == 0) return "IGUAL";
        if (ourPrice.compareTo(lowest.multiply(BigDecimal.valueOf(1.05))) <= 0) return "ATENCAO";
        return "ALTO";
    }
}
