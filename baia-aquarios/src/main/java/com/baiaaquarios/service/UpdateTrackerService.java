package com.baiaaquarios.service;

import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Rastreia em tempo real quais produtos estao sendo atualizados.
 * Consultado via polling pelo frontend a cada 1.5s.
 */
@Service
public class UpdateTrackerService {

    // IDs de produtos atualmente em processo de busca
    private final Set<Long> updating = ConcurrentHashMap.newKeySet();

    // Progresso da atualizacao em massa
    private volatile boolean bulkRunning = false;
    private final AtomicInteger bulkTotal     = new AtomicInteger(0);
    private final AtomicInteger bulkCompleted = new AtomicInteger(0);
    private volatile String currentProductName = "";

    public void startBulk(int total) {
        bulkRunning = true;
        bulkTotal.set(total);
        bulkCompleted.set(0);
        currentProductName = "";
    }

    public void finishBulk() {
        bulkRunning = false;
        updating.clear();
        currentProductName = "";
    }

    public void startProduct(Long id, String name) {
        updating.add(id);
        currentProductName = name;
    }

    public void finishProduct(Long id) {
        updating.remove(id);
        bulkCompleted.incrementAndGet();
    }

    public StatusSnapshot snapshot() {
        return new StatusSnapshot(
            bulkRunning,
            bulkTotal.get(),
            bulkCompleted.get(),
            Collections.unmodifiableSet(updating),
            currentProductName
        );
    }

    public record StatusSnapshot(
        boolean running,
        int total,
        int completed,
        Set<Long> updatingIds,
        String currentProduct
    ) {
        public int percent() {
            return total > 0 ? (int) ((completed * 100.0) / total) : 0;
        }
    }
}
