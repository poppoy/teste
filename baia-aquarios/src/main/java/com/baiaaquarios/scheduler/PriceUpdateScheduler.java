package com.baiaaquarios.scheduler;

import com.baiaaquarios.service.ProductService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class PriceUpdateScheduler {

    private final ProductService productService;

    // Atualiza precos todo dia as 06:00 da manha
    @Scheduled(cron = "${app.scraper.schedule-cron}")
    public void updatePricesDaily() {
        log.info("=== Iniciando atualizacao automatica de precos ===");
        try {
            productService.updateAllPrices();
            log.info("=== Atualizacao automatica concluida ===");
        } catch (Exception e) {
            log.error("Erro na atualizacao automatica: {}", e.getMessage(), e);
        }
    }
}
