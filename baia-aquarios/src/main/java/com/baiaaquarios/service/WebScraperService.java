package com.baiaaquarios.service;

import com.baiaaquarios.model.CompetitorPrice;
import com.baiaaquarios.model.CompetitorPrice.Competitor;
import com.baiaaquarios.model.Product;
import lombok.extern.slf4j.Slf4j;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Service
@Slf4j
public class WebScraperService {

    private static final int MAX_PRICES = 5;

    @Value("${app.scraper.timeout-ms:8000}")
    private int timeoutMs;

    @Value("${app.scraper.user-agent}")
    private String userAgent;

    // === PETZ ===
    public Optional<CompetitorPrice> scrapePetz(Product product) {
        String searchUrl = buildPetzUrl(product.getName());
        try {
            Document doc = Jsoup.connect(searchUrl)
                .userAgent(userAgent)
                .timeout(timeoutMs)
                .referrer("https://www.petz.com.br")
                .header("Accept-Language", "pt-BR,pt;q=0.9")
                .get();

            Elements priceEls = doc.select("[class*='price']:not([class*='from']), [data-testid='price-value']");
            List<BigDecimal> found = extractPrices(priceEls);
            if (found.isEmpty()) {
                BigDecimal fallback = extractPriceFromText(doc.text());
                if (fallback != null) found = List.of(fallback);
            }
            final List<BigDecimal> prices = found;

            if (prices.isEmpty()) {
                return buildFallback(product, Competitor.PETZ, searchUrl);
            }

            BigDecimal avg = average(prices);
            String productUrl = extractFirstProductUrl(doc, "a[href*='/produto/']", "https://www.petz.com.br");
            String title      = extractFirstTitle(doc, "[class*='product-title'], [class*='product-name'], h2, h3");

            var result = buildResult(product, Competitor.PETZ, avg,
                productUrl != null ? productUrl : searchUrl, title);
            result.ifPresent(cp -> cp.setItemCount(prices.size()));
            log.info("Petz '{}' → média R$ {} ({} resultados)", product.getName(), avg, prices.size());
            return result;

        } catch (Exception e) {
            log.warn("Erro scraping Petz para '{}': {}", product.getName(), e.getMessage());
            return buildFallback(product, Competitor.PETZ, searchUrl);
        }
    }

    // === COBASI ===
    public Optional<CompetitorPrice> scrapeCobasi(Product product) {
        String searchUrl = buildCobasiUrl(product.getName());
        try {
            Document doc = Jsoup.connect(searchUrl)
                .userAgent(userAgent)
                .timeout(timeoutMs)
                .referrer("https://www.cobasi.com.br")
                .header("Accept-Language", "pt-BR,pt;q=0.9")
                .get();

            Elements priceEls = doc.select("[class*='sales-price'], [class*='price-final'], [class*='preco']");
            List<BigDecimal> found = extractPrices(priceEls);
            if (found.isEmpty()) {
                BigDecimal fallback = extractPriceFromText(doc.text());
                if (fallback != null) found = List.of(fallback);
            }
            final List<BigDecimal> prices = found;

            if (prices.isEmpty()) {
                return buildFallback(product, Competitor.COBASI, searchUrl);
            }

            BigDecimal avg = average(prices);
            String productUrl = extractFirstProductUrl(doc, "a[href*='/produto/'], a[href*='/p/']", "https://www.cobasi.com.br");
            String title      = extractFirstTitle(doc, ".product-name, .product-title, h2");

            var result = buildResult(product, Competitor.COBASI, avg,
                productUrl != null ? productUrl : searchUrl, title);
            result.ifPresent(cp -> cp.setItemCount(prices.size()));
            log.info("Cobasi '{}' → média R$ {} ({} resultados)", product.getName(), avg, prices.size());
            return result;

        } catch (Exception e) {
            log.warn("Erro scraping Cobasi para '{}': {}", product.getName(), e.getMessage());
            return buildFallback(product, Competitor.COBASI, searchUrl);
        }
    }

    // === AMAZON ===
    public Optional<CompetitorPrice> scrapeAmazon(Product product) {
        String searchUrl = buildAmazonUrl(product.getName());
        try {
            Document doc = Jsoup.connect(searchUrl)
                .userAgent(userAgent)
                .timeout(timeoutMs)
                .referrer("https://www.amazon.com.br")
                .header("Accept-Language", "pt-BR,pt;q=0.9")
                .header("Accept", "text/html,application/xhtml+xml")
                .get();

            Elements priceEls = doc.select(".a-price-whole, .a-offscreen, [class*='price']");
            List<BigDecimal> prices = extractPrices(priceEls);

            if (prices.isEmpty()) {
                return buildFallback(product, Competitor.AMAZON, searchUrl);
            }

            BigDecimal avg = average(prices);
            String productUrl = extractFirstProductUrl(doc, "a[href*='/dp/']", "https://www.amazon.com.br");
            String title      = extractFirstTitle(doc, ".a-size-medium.a-color-base, h2 a span");

            var result = buildResult(product, Competitor.AMAZON, avg,
                productUrl != null ? productUrl : searchUrl, title);
            result.ifPresent(cp -> cp.setItemCount(prices.size()));
            log.info("Amazon '{}' → média R$ {} ({} resultados)", product.getName(), avg, prices.size());
            return result;

        } catch (Exception e) {
            log.warn("Erro scraping Amazon para '{}': {}", product.getName(), e.getMessage());
            return buildFallback(product, Competitor.AMAZON, searchUrl);
        }
    }

    // === Utilitários ===

    /** Coleta até MAX_PRICES preços válidos (> R$ 1,00) dos elementos fornecidos */
    private List<BigDecimal> extractPrices(Elements elements) {
        List<BigDecimal> prices = new ArrayList<>();
        for (Element el : elements) {
            BigDecimal price = parseBRL(el.text());
            if (price != null && price.compareTo(BigDecimal.ONE) > 0) {
                prices.add(price);
                if (prices.size() >= MAX_PRICES) break;
            }
        }
        return prices;
    }

    private BigDecimal average(List<BigDecimal> prices) {
        BigDecimal sum = prices.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        return sum.divide(BigDecimal.valueOf(prices.size()), 2, RoundingMode.HALF_UP);
    }

    private BigDecimal extractPriceFromText(String text) {
        var matcher = java.util.regex.Pattern
            .compile("R\\$\\s*([\\d.]+,[\\d]{2})")
            .matcher(text);
        if (matcher.find()) {
            return parseBRL(matcher.group(1));
        }
        return null;
    }

    private BigDecimal parseBRL(String text) {
        if (text == null || text.isBlank()) return null;
        try {
            String clean = text.replaceAll("[^\\d,.]", "")
                .replace(".", "")
                .replace(",", ".");
            if (clean.isBlank()) return null;
            BigDecimal val = new BigDecimal(clean);
            return val.compareTo(BigDecimal.ZERO) > 0 ? val : null;
        } catch (Exception e) {
            return null;
        }
    }

    private String extractFirstProductUrl(Document doc, String cssSelector, String baseUrl) {
        Element link = doc.selectFirst(cssSelector);
        if (link == null) return null;
        String href = link.attr("href");
        if (href.startsWith("http")) return href;
        if (href.startsWith("/")) return baseUrl + href;
        return null;
    }

    private String extractFirstTitle(Document doc, String cssSelector) {
        Element el = doc.selectFirst(cssSelector);
        return el != null ? el.text().trim() : null;
    }

    private Optional<CompetitorPrice> buildResult(Product product, Competitor competitor,
                                                   BigDecimal price, String url, String title) {
        CompetitorPrice cp = new CompetitorPrice();
        cp.setProduct(product);
        cp.setCompetitor(competitor);
        cp.setPrice(price);
        cp.setProductUrl(url);
        cp.setFoundProductName(title);
        return Optional.of(cp);
    }

    private Optional<CompetitorPrice> buildFallback(Product product, Competitor competitor, String searchUrl) {
        CompetitorPrice cp = new CompetitorPrice();
        cp.setProduct(product);
        cp.setCompetitor(competitor);
        cp.setPrice(null);
        cp.setProductUrl(searchUrl);
        cp.setFoundProductName(null);
        return Optional.of(cp);
    }

    // === URLs de busca ===

    public String buildPetzUrl(String productName) {
        String encoded = URLEncoder.encode(productName, StandardCharsets.UTF_8);
        return "https://www.petz.com.br/busca?q=" + encoded;
    }

    public String buildCobasiUrl(String productName) {
        String encoded = URLEncoder.encode(productName, StandardCharsets.UTF_8);
        return "https://www.cobasi.com.br/busca?q=" + encoded;
    }

    public String buildAmazonUrl(String productName) {
        String encoded = URLEncoder.encode(productName + " aquario", StandardCharsets.UTF_8);
        return "https://www.amazon.com.br/s?k=" + encoded;
    }
}
