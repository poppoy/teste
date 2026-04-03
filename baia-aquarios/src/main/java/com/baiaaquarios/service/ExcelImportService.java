package com.baiaaquarios.service;

import com.baiaaquarios.model.Category;
import com.baiaaquarios.model.Product;
import com.baiaaquarios.repository.CategoryRepository;
import com.baiaaquarios.repository.ProductRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class ExcelImportService {

    private final CategoryRepository categoryRepository;
    private final ProductRepository productRepository;

    @Transactional
    public ImportResult importFromStream(InputStream inputStream) throws IOException {
        List<String> errors = new ArrayList<>();
        int imported = 0;
        int updated = 0;

        try (Workbook workbook = new XSSFWorkbook(inputStream)) {
            Sheet sheet = workbook.getSheetAt(0);

            // Estrutura do Excel: B-D lado esquerdo, F-H lado direito
            // Linha de categoria: tem texto em B ou F mas sem valor em C/D ou G/H
            // Linha de produto: tem texto e valores numéricos

            Category currentCategoryLeft = null;
            Category currentCategoryRight = null;

            for (int rowIdx = 1; rowIdx <= sheet.getLastRowNum(); rowIdx++) {
                Row row = sheet.getRow(rowIdx);
                if (row == null) continue;

                String nameLeft = getStringValue(row, 1);   // coluna B (index 1)
                String nameRight = getStringValue(row, 5);  // coluna F (index 5)
                Double qtyLeft = getNumericValue(row, 2);   // coluna C
                Double priceLeft = getNumericValue(row, 3); // coluna D
                Double qtyRight = getNumericValue(row, 6);  // coluna G
                Double priceRight = getNumericValue(row, 7); // coluna H

                // Detecta cabecalho de categoria (lado esquerdo)
                if (nameLeft != null && !nameLeft.isBlank()) {
                    if (qtyLeft == null && priceLeft == null) {
                        // e uma categoria
                        currentCategoryLeft = getOrCreateCategory(nameLeft.trim());
                        log.debug("Categoria (esquerda): {}", nameLeft);
                    } else if (currentCategoryLeft != null) {
                        // e um produto
                        var result = saveProduct(nameLeft.trim(), currentCategoryLeft,
                            qtyLeft != null ? qtyLeft.intValue() : null,
                            priceLeft != null ? BigDecimal.valueOf(priceLeft) : null);
                        if (result == 1) imported++;
                        else if (result == 2) updated++;
                    }
                }

                // Detecta cabecalho de categoria (lado direito)
                if (nameRight != null && !nameRight.isBlank()) {
                    if (qtyRight == null && priceRight == null) {
                        currentCategoryRight = getOrCreateCategory(nameRight.trim());
                        log.debug("Categoria (direita): {}", nameRight);
                    } else if (currentCategoryRight != null) {
                        var result = saveProduct(nameRight.trim(), currentCategoryRight,
                            qtyRight != null ? qtyRight.intValue() : null,
                            priceRight != null ? BigDecimal.valueOf(priceRight) : null);
                        if (result == 1) imported++;
                        else if (result == 2) updated++;
                    }
                }
            }
        }

        log.info("Importacao concluida: {} novos, {} atualizados, {} erros", imported, updated, errors.size());
        return new ImportResult(imported, updated, errors);
    }

    @Transactional
    public ImportResult importFromMultipart(MultipartFile file) throws IOException {
        return importFromStream(file.getInputStream());
    }

    private Category getOrCreateCategory(String name) {
        return categoryRepository.findByName(name)
            .orElseGet(() -> categoryRepository.save(new Category(name)));
    }

    /**
     * @return 1 = novo, 2 = atualizado, 0 = ignorado
     */
    private int saveProduct(String name, Category category, Integer qty, BigDecimal price) {
        var existing = productRepository.findByNameIgnoreCase(name);
        if (existing.isPresent()) {
            Product p = existing.get();
            p.setCategory(category);
            if (qty != null) p.setStockQuantity(qty);
            if (price != null) p.setOurPrice(price);
            productRepository.save(p);
            return 2;
        } else {
            Product p = new Product();
            p.setName(name);
            p.setCategory(category);
            p.setStockQuantity(qty);
            p.setOurPrice(price);
            productRepository.save(p);
            return 1;
        }
    }

    private String getStringValue(Row row, int colIndex) {
        Cell cell = row.getCell(colIndex);
        if (cell == null) return null;
        return switch (cell.getCellType()) {
            case STRING -> cell.getStringCellValue();
            case NUMERIC -> String.valueOf((long) cell.getNumericCellValue());
            case FORMULA -> cell.getCachedFormulaResultType() == CellType.STRING
                ? cell.getRichStringCellValue().getString()
                : String.valueOf(cell.getNumericCellValue());
            default -> null;
        };
    }

    private Double getNumericValue(Row row, int colIndex) {
        Cell cell = row.getCell(colIndex);
        if (cell == null) return null;
        return switch (cell.getCellType()) {
            case NUMERIC -> cell.getNumericCellValue();
            case FORMULA -> cell.getCachedFormulaResultType() == CellType.NUMERIC
                ? cell.getNumericCellValue() : null;
            default -> null;
        };
    }

    public record ImportResult(int imported, int updated, List<String> errors) {
        public int total() { return imported + updated; }
        public boolean hasErrors() { return !errors.isEmpty(); }
    }
}
