package com.baiaaquarios.model;

import com.baiaaquarios.model.CompetitorPrice.Competitor;

import java.math.BigDecimal;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * DTO de visualizacao - resolve o problema do Thymeleaf com stream/lambda.
 * Mapeia os precos dos concorrentes por enum para acesso direto no template.
 */
public class ProductView {

    private final Product product;
    private final Map<Competitor, CompetitorPrice> priceMap;

    public ProductView(Product product) {
        this.product = product;
        this.priceMap = new EnumMap<>(Competitor.class);
        List<CompetitorPrice> prices = product.getCompetitorPrices();
        if (prices != null) {
            for (CompetitorPrice cp : prices) {
                priceMap.put(cp.getCompetitor(), cp);
            }
        }
    }

    // Produto base
    public Long getId()            { return product.getId(); }
    public String getName()        { return product.getName(); }
    public String getBarcode()     { return product.getBarcode(); }
    public Category getCategory()  { return product.getCategory(); }
    public Integer getStock()      { return product.getStockQuantity(); }
    public BigDecimal getOurPrice(){ return product.getOurPrice(); }
    public String getStatus()      { return product.getPriceStatus(); }
    public BigDecimal getLowest()  { return product.getLowestCompetitorPrice(); }

    // Acesso direto por concorrente — Thymeleaf usa getMercadoLivre(), getPetz(), etc.
    public CompetitorPrice getMercadoLivre() { return priceMap.get(Competitor.MERCADO_LIVRE); }
    public CompetitorPrice getPetz()         { return priceMap.get(Competitor.PETZ); }
    public CompetitorPrice getCobasi()       { return priceMap.get(Competitor.COBASI); }
    public CompetitorPrice getAmazon()       { return priceMap.get(Competitor.AMAZON); }

    // Diferenca de preco em relacao ao menor concorrente
    public BigDecimal getPriceDiff() {
        if (product.getOurPrice() == null || getLowest() == null) return null;
        return product.getOurPrice().subtract(getLowest());
    }

    public boolean isAboveMarket() {
        BigDecimal diff = getPriceDiff();
        return diff != null && diff.compareTo(BigDecimal.ZERO) > 0;
    }
}
