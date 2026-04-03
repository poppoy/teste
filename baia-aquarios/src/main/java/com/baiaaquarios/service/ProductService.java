package com.baiaaquarios.service;

import com.baiaaquarios.model.Category;
import com.baiaaquarios.model.CompetitorPrice;
import com.baiaaquarios.model.CompetitorPrice.Competitor;
import com.baiaaquarios.model.Product;
import com.baiaaquarios.model.ProductView;
import com.baiaaquarios.repository.CategoryRepository;
import com.baiaaquarios.repository.CompetitorPriceRepository;
import com.baiaaquarios.repository.ProductRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class ProductService {

    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;
    private final CompetitorPriceRepository competitorPriceRepository;
    private final MercadoLivreService mercadoLivreService;
    private final WebScraperService webScraperService;
    private final UpdateTrackerService tracker;

    // === Consultas que retornam ProductView (para uso nos templates) ===

    public List<ProductView> findAllViews() {
        return productRepository.findAllWithCompetitorPrices()
            .stream().map(ProductView::new).toList();
    }

    public List<ProductView> searchViews(String query) {
        return productRepository.searchByName(query)
            .stream().map(ProductView::new).toList();
    }

    public List<ProductView> findByCategoryViews(Long categoryId) {
        return productRepository.findByCategoryIdWithPrices(categoryId)
            .stream().map(ProductView::new).toList();
    }

    // === Consultas internas (para estatisticas / updates) ===

    public List<Product> findAll() {
        return productRepository.findAllWithCompetitorPrices();
    }

    public List<Category> findAllCategories() {
        return categoryRepository.findAll();
    }

    public Optional<Product> findById(Long id) {
        return productRepository.findById(id);
    }

    // === Atualizacao de precos ===

    @Transactional
    public void updatePricesForProduct(Product product) {
        log.info("Atualizando precos para: {}", product.getName());
        tracker.startProduct(product.getId(), product.getName());
        try {
            mercadoLivreService.searchPrice(product)
                .ifPresent(cp -> saveOrUpdateCompetitorPrice(product, cp));
            webScraperService.scrapePetz(product)
                .ifPresent(cp -> saveOrUpdateCompetitorPrice(product, cp));
            webScraperService.scrapeCobasi(product)
                .ifPresent(cp -> saveOrUpdateCompetitorPrice(product, cp));
            webScraperService.scrapeAmazon(product)
                .ifPresent(cp -> saveOrUpdateCompetitorPrice(product, cp));
        } finally {
            tracker.finishProduct(product.getId());
        }
    }

    @Transactional
    public void updateAllPrices() {
        List<Product> products = productRepository.findAll();
        log.info("Iniciando atualizacao para {} produtos", products.size());
        tracker.startBulk(products.size());
        try {
            for (Product product : products) {
                try {
                    updatePricesForProduct(product);
                    Thread.sleep(400);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                } catch (Exception e) {
                    log.error("Erro ao atualizar '{}': {}", product.getName(), e.getMessage());
                    tracker.finishProduct(product.getId());
                }
            }
        } finally {
            tracker.finishBulk();
        }
    }

    public UpdateTrackerService.StatusSnapshot getUpdateStatus() {
        return tracker.snapshot();
    }

    /** Busca os atributos/características do produto no ML usando o itemId armazenado */
    @Transactional(readOnly = true)
    public List<Map<String, String>> getProductMlAttributes(Long productId) {
        if (productId == null) return List.of();
        return productRepository.findById(productId)
            .map(product -> {
                String itemId = product.getCompetitorPrices().stream()
                    .filter(cp -> Competitor.MERCADO_LIVRE.equals(cp.getCompetitor())
                               && cp.getMlItemId() != null)
                    .findFirst()
                    .map(CompetitorPrice::getMlItemId)
                    .orElse(null);
                return itemId != null
                    ? mercadoLivreService.fetchItemAttributes(itemId)
                    : List.<Map<String, String>>of();
            })
            .orElse(List.of());
    }

    /** Retorna produtos que possuem preço cadastrado para um concorrente específico */
    public List<ProductView> findCompareViews(String competitor) {
        return findAllViews().stream()
            .filter(pv -> {
                CompetitorPrice cp = switch (competitor) {
                    case "MERCADO_LIVRE" -> pv.getMercadoLivre();
                    case "PETZ"         -> pv.getPetz();
                    case "COBASI"       -> pv.getCobasi();
                    case "AMAZON"       -> pv.getAmazon();
                    default             -> null;
                };
                return cp != null && cp.getPrice() != null;
            })
            .toList();
    }

    private void saveOrUpdateCompetitorPrice(Product product, CompetitorPrice newCp) {
        competitorPriceRepository
            .findByProductAndCompetitor(product, newCp.getCompetitor())
            .ifPresentOrElse(existing -> {
                existing.setPrice(newCp.getPrice());
                existing.setProductUrl(newCp.getProductUrl());
                existing.setFoundProductName(newCp.getFoundProductName());
                competitorPriceRepository.save(existing);
            }, () -> competitorPriceRepository.save(newCp));
    }

    // === Estatisticas para o dashboard ===

    public DashboardStats getDashboardStats() {
        List<Product> products = productRepository.findAllWithCompetitorPrices();
        long total = products.size();
        long competitive = products.stream().filter(p -> "COMPETITIVO".equals(p.getPriceStatus())).count();
        long attention   = products.stream().filter(p -> "ATENCAO".equals(p.getPriceStatus())).count();
        long high        = products.stream().filter(p -> "ALTO".equals(p.getPriceStatus())).count();
        long noPrice     = products.stream().filter(p -> "SEM_PRECO".equals(p.getPriceStatus())).count();
        long noRef       = products.stream().filter(p -> "SEM_REFERENCIA".equals(p.getPriceStatus())).count();

        List<Product> urgent = products.stream()
            .filter(p -> "ALTO".equals(p.getPriceStatus()) && p.getOurPrice() != null)
            .sorted((a, b) -> {
                BigDecimal diffA = a.getOurPrice().subtract(safeLowest(a));
                BigDecimal diffB = b.getOurPrice().subtract(safeLowest(b));
                return diffB.compareTo(diffA);
            })
            .limit(10).toList();

        Map<String, Long> byCategory = products.stream()
            .collect(Collectors.groupingBy(
                p -> p.getCategory() != null ? p.getCategory().getName() : "Sem categoria",
                Collectors.counting()
            ));

        return new DashboardStats(total, competitive, attention, high, noPrice, noRef, urgent, byCategory);
    }

    private BigDecimal safeLowest(Product p) {
        BigDecimal lowest = p.getLowestCompetitorPrice();
        return lowest != null ? lowest : BigDecimal.ZERO;
    }

    public record DashboardStats(
        long total, long competitive, long attention, long high,
        long noPrice, long noReference,
        List<Product> urgentProducts,
        Map<String, Long> productsByCategory
    ) {}
}
