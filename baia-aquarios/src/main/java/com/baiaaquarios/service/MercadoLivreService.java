package com.baiaaquarios.service;

import com.baiaaquarios.model.CompetitorPrice;
import com.baiaaquarios.model.CompetitorPrice.Competitor;
import com.baiaaquarios.model.Product;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
@Slf4j
public class MercadoLivreService {

    private static final String ML_API      = "https://api.mercadolibre.com/sites/MLB/search";
    private static final String ML_ITEM_API = "https://api.mercadolibre.com/items/";

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final HttpClient httpClient;

    @Value("${app.scraper.timeout-ms:10000}")
    private int timeoutMs;

    public MercadoLivreService() {
        this.httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .version(HttpClient.Version.HTTP_1_1)
            .build();
    }

    public Optional<CompetitorPrice> searchPrice(Product product) {
        Optional<CompetitorPrice> result = doSearch(product.getName(), product);
        if (result.isEmpty() || result.get().getPrice() == null) {
            String simplified = product.getName().replaceAll("\\d+\\s*(ml|g|kg|L)\\b", "").trim();
            if (!simplified.equalsIgnoreCase(product.getName())) {
                result = doSearch(simplified, product);
            }
        }
        return result;
    }

    private Optional<CompetitorPrice> doSearch(String query, Product product) {
        try {
            String encoded = URLEncoder.encode(query, StandardCharsets.UTF_8);
            String url = ML_API + "?q=" + encoded + "&limit=10";

            HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .header("Accept", "application/json")
                .header("User-Agent", "Mozilla/5.0")
                .timeout(Duration.ofMillis(timeoutMs))
                .GET()
                .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

            if (response.statusCode() != 200) {
                log.warn("ML API status {} para '{}'", response.statusCode(), query);
                return buildFallback(product);
            }

            JsonNode results = objectMapper.readTree(response.body()).path("results");
            if (results.isEmpty()) {
                return buildFallback(product);
            }

            List<Double> prices = new ArrayList<>();
            String firstItemId   = null;
            String firstPermalink = null;
            String firstTitle    = null;

            for (JsonNode item : results) {
                double price = item.path("price").asDouble(0);
                if (price <= 0) continue;
                prices.add(price);
                if (firstItemId == null) {
                    firstItemId    = item.path("id").asText(null);
                    firstPermalink = item.path("permalink").asText(null);
                    firstTitle     = item.path("title").asText(null);
                }
            }

            if (prices.isEmpty()) return buildFallback(product);

            double avg = prices.stream().mapToDouble(Double::doubleValue).average().orElse(0);

            CompetitorPrice cp = new CompetitorPrice();
            cp.setProduct(product);
            cp.setCompetitor(Competitor.MERCADO_LIVRE);
            cp.setPrice(BigDecimal.valueOf(avg).setScale(2, RoundingMode.HALF_UP));
            cp.setProductUrl(firstPermalink != null && !firstPermalink.isBlank()
                ? firstPermalink : buildSearchUrl(product.getName()));
            cp.setFoundProductName(firstTitle);
            cp.setMlItemId(firstItemId);
            cp.setItemCount(prices.size());

            log.info("ML '{}' → média R$ {} ({} resultados)", product.getName(),
                cp.getPrice(), prices.size());
            return Optional.of(cp);

        } catch (Exception e) {
            log.error("Erro ML para '{}': {}", query, e.getMessage());
            return buildFallback(product);
        }
    }

    /**
     * Busca os atributos/características de um item específico do ML.
     * Retorna lista de {name, value} para exibição na ficha do produto.
     */
    public List<Map<String, String>> fetchItemAttributes(String itemId) {
        if (itemId == null || itemId.isBlank()) return List.of();
        try {
            String url = ML_ITEM_API + itemId + "/attributes";
            HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .header("Accept", "application/json")
                .timeout(Duration.ofMillis(timeoutMs))
                .GET()
                .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) return List.of();

            JsonNode attrs = objectMapper.readTree(response.body());
            List<Map<String, String>> result = new ArrayList<>();
            for (JsonNode attr : attrs) {
                String name  = attr.path("name").asText("");
                String value = attr.path("value_name").asText("");
                if (!name.isBlank() && !value.isBlank() && !"-".equals(value)) {
                    Map<String, String> entry = new LinkedHashMap<>();
                    entry.put("name",  name);
                    entry.put("value", value);
                    result.add(entry);
                }
            }
            return result;
        } catch (Exception e) {
            log.error("Erro ao buscar atributos ML para {}: {}", itemId, e.getMessage());
            return List.of();
        }
    }

    private Optional<CompetitorPrice> buildFallback(Product product) {
        CompetitorPrice cp = new CompetitorPrice();
        cp.setProduct(product);
        cp.setCompetitor(Competitor.MERCADO_LIVRE);
        cp.setPrice(null);
        cp.setProductUrl(buildSearchUrl(product.getName()));
        cp.setFoundProductName(null);
        return Optional.of(cp);
    }

    public String buildSearchUrl(String productName) {
        String encoded = URLEncoder.encode(productName, StandardCharsets.UTF_8);
        return "https://www.mercadolivre.com.br/jm/search?as_word=" + encoded;
    }
}
