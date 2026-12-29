package com.QuickBites.app.controller;

import com.QuickBites.app.DTO.*;
import com.QuickBites.app.services.*;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/admin")
public class AdminController {
    private final FoodCategoryService categories;
    private final FoodItemService items;
    private final FoodVariantService variants;

    public AdminController(FoodCategoryService categories, FoodItemService items, FoodVariantService variants) {
        this.categories = categories;
        this.items = items;
        this.variants = variants;
    }

    @PostMapping("/food-categories") @ResponseStatus(HttpStatus.CREATED)
    public CategoryResponseDTO addCategory(@Valid @RequestBody CreateFoodCategoryDTO body) { return categories.save(null, body); }
    @PutMapping("/food-categories/{id}")
    public CategoryResponseDTO editCategory(@PathVariable Long id, @Valid @RequestBody CreateFoodCategoryDTO body) {
        return categories.save(id, body);
    }
    @DeleteMapping("/food-categories/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteCategory(@PathVariable Long id) { categories.delete(id); }

    @PostMapping("/food-items") @ResponseStatus(HttpStatus.CREATED)
    public FoodItemResponseDTO addItem(@Valid @RequestBody CreateFoodItemDTO body) { return items.save(null, body); }
    @PutMapping("/food-items/{id}")
    public FoodItemResponseDTO editItem(@PathVariable Long id, @Valid @RequestBody CreateFoodItemDTO body) {
        return items.save(id, body);
    }
    @DeleteMapping("/food-items/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteItem(@PathVariable Long id) { items.delete(id); }

    @PostMapping("/food-variants") @ResponseStatus(HttpStatus.CREATED)
    public FoodVariantResponseDTO addVariant(@Valid @RequestBody CreateFoodVariantDTO body) { return variants.save(null, body); }
    @PutMapping("/food-variants/{id}")
    public FoodVariantResponseDTO editVariant(@PathVariable Long id, @Valid @RequestBody CreateFoodVariantDTO body) {
        return variants.save(id, body);
    }
    @DeleteMapping("/food-variants/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteVariant(@PathVariable Long id) { variants.delete(id); }
}
