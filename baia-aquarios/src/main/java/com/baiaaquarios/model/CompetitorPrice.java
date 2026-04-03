package com.baiaaquarios.model;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "competitor_prices")
@Data
@NoArgsConstructor
public class CompetitorPrice {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Competitor competitor;

    @Column(precision = 10, scale = 2)
    private BigDecimal price;

    @Column(length = 1000)
    private String productUrl;

    private String foundProductName;

    /** ID do item no Mercado Livre (ex: MLB123456) para buscar atributos */
    @Column(length = 50)
    private String mlItemId;

    /** Quantos resultados foram encontrados e usados no cálculo da média */
    private Integer itemCount;

    private LocalDateTime lastChecked;

    @PrePersist
    @PreUpdate
    public void preSave() {
        this.lastChecked = LocalDateTime.now();
    }

    public enum Competitor {
        MERCADO_LIVRE("Mercado Livre", "https://www.mercadolivre.com.br"),
        AMAZON("Amazon", "https://www.amazon.com.br"),
        PETZ("Petz", "https://www.petz.com.br"),
        COBASI("Cobasi", "https://www.cobasi.com.br");

        private final String displayName;
        private final String baseUrl;

        Competitor(String displayName, String baseUrl) {
            this.displayName = displayName;
            this.baseUrl = baseUrl;
        }

        public String getDisplayName() { return displayName; }
        public String getBaseUrl() { return baseUrl; }
    }
}
