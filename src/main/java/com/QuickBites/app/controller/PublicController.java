package com.QuickBites.app.controller;

import com.QuickBites.app.DTO.*;
import com.QuickBites.app.services.*;
import com.QuickBites.app.utilities.Pages;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import org.springframework.data.web.PagedModel;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/public")
@SecurityRequirements
public class PublicController {
    private final FoodCategoryService categories;
    private final FoodItemService items;
    private final FoodVariantService variants;

    public PublicController(FoodCategoryService categories, FoodItemService items, FoodVariantService variants) {
        this.categories = categories;
        this.items = items;
        this.variants = variants;
    }

    @GetMapping("/food-categories")
    public PagedModel<CategoryResponseDTO> categories(@RequestParam(defaultValue="0") int page, @RequestParam(defaultValue="20") int size) {
        return new PagedModel<>(categories.list(Pages.byId(page, size)));
    }
    @GetMapping("/food-categories/{id}")
    public CategoryResponseDTO category(@PathVariable Long id) { return categories.get(id); }

    @GetMapping("/food-items")
    public PagedModel<FoodItemResponseDTO> items(@RequestParam(defaultValue="0") int page, @RequestParam(defaultValue="20") int size) {
        return new PagedModel<>(items.list(Pages.byId(page, size)));
    }
    @GetMapping("/food-items/{id}")
    public FoodItemResponseDTO item(@PathVariable Long id) { return items.get(id); }

    @GetMapping("/food-variants")
    public PagedModel<FoodVariantResponseDTO> variants(@RequestParam(defaultValue="0") int page, @RequestParam(defaultValue="20") int size) {
        return new PagedModel<>(variants.list(Pages.byId(page, size)));
    }
    @GetMapping("/food-variants/{id}")
    public FoodVariantResponseDTO variant(@PathVariable Long id) { return variants.get(id); }
}
