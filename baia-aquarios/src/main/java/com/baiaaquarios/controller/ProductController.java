package com.baiaaquarios.controller;

import com.baiaaquarios.service.ProductService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequiredArgsConstructor
@Slf4j
public class ProductController {

    private final ProductService productService;

    @GetMapping("/products")
    public String products(@RequestParam(required = false) String q,
                           @RequestParam(required = false) Long categoryId,
                           Model model) {

        var products = (q != null && !q.isBlank())
            ? productService.searchViews(q)
            : (categoryId != null)
                ? productService.findByCategoryViews(categoryId)
                : productService.findAllViews();

        model.addAttribute("products", products);
        model.addAttribute("categories", productService.findAllCategories());
        model.addAttribute("query", q);
        model.addAttribute("selectedCategory", categoryId);
        model.addAttribute("totalProducts", products.size());
        return "products";
    }

    @PostMapping("/products/{id}/update-price")
    public String updateProductPrice(@PathVariable Long id,
                                     RedirectAttributes redirectAttributes) {
        productService.findById(id).ifPresentOrElse(
            product -> {
                new Thread(() -> productService.updatePricesForProduct(product)).start();
                redirectAttributes.addFlashAttribute("success",
                    "Buscando precos para: " + product.getName() + " — aguarde alguns segundos.");
            },
            () -> redirectAttributes.addFlashAttribute("error", "Produto nao encontrado.")
        );
        return "redirect:/products";
    }

    /** Polling endpoint — retorna status da atualizacao em JSON */
    @GetMapping("/api/update-status")
    @ResponseBody
    public ResponseEntity<?> updateStatus() {
        var snap = productService.getUpdateStatus();
        return ResponseEntity.ok(new java.util.HashMap<String, Object>() {{
            put("running",        snap.running());
            put("total",          snap.total());
            put("completed",      snap.completed());
            put("percent",        snap.percent());
            put("updatingIds",    snap.updatingIds());
            put("currentProduct", snap.currentProduct());
        }});
    }

    /** Retorna atributos/características do produto buscados no ML */
    @GetMapping("/api/products/{id}/details")
    @ResponseBody
    public ResponseEntity<?> productDetails(@PathVariable Long id) {
        var attributes = productService.getProductMlAttributes(id);
        return ResponseEntity.ok(java.util.Map.of("attributes", attributes));
    }
}
