package com.baiaaquarios.controller;

import com.baiaaquarios.service.ExcelImportService;
import com.baiaaquarios.service.ProductService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequiredArgsConstructor
@Slf4j
public class DashboardController {

    private final ProductService productService;
    private final ExcelImportService excelImportService;

    @GetMapping({"/", "/dashboard"})
    public String dashboard(Model model) {
        var stats = productService.getDashboardStats();
        model.addAttribute("stats", stats);
        model.addAttribute("categories", productService.findAllCategories());
        return "dashboard";
    }

    @GetMapping("/login")
    public String loginPage() {
        return "login";
    }

    @PostMapping("/import")
    public String importExcel(@RequestParam("file") MultipartFile file,
                              RedirectAttributes redirectAttributes) {
        if (file.isEmpty()) {
            redirectAttributes.addFlashAttribute("error", "Selecione um arquivo Excel (.xlsx)");
            return "redirect:/dashboard";
        }

        try {
            var result = excelImportService.importFromMultipart(file);
            String msg = String.format("Importacao concluida: %d novos produtos, %d atualizados",
                result.imported(), result.updated());
            redirectAttributes.addFlashAttribute("success", msg);
            if (result.hasErrors()) {
                redirectAttributes.addFlashAttribute("warnings", result.errors());
            }
        } catch (Exception e) {
            log.error("Erro na importacao do Excel: {}", e.getMessage(), e);
            redirectAttributes.addFlashAttribute("error", "Erro ao importar: " + e.getMessage());
        }

        return "redirect:/dashboard";
    }

    @GetMapping("/compare")
    public String comparePage(@RequestParam String competitor, Model model) {
        model.addAttribute("products",   productService.findCompareViews(competitor));
        model.addAttribute("competitor", competitor);
        model.addAttribute("categories", productService.findAllCategories());
        return "compare";
    }

    @PostMapping("/update-prices")
    public String updateAllPrices(RedirectAttributes redirectAttributes) {
        try {
            // Executa em background para nao travar o request
            new Thread(() -> productService.updateAllPrices()).start();
            redirectAttributes.addFlashAttribute("success",
                "Atualizacao de precos iniciada em segundo plano. Aguarde alguns minutos.");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("error", "Erro ao iniciar atualizacao: " + e.getMessage());
        }
        return "redirect:/dashboard";
    }
}
