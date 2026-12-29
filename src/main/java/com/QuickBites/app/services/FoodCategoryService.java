package com.QuickBites.app.services;

import com.QuickBites.app.DTO.*;
import com.QuickBites.app.Exception.ResourceNotFoundException;
import com.QuickBites.app.entities.FoodCategory;
import com.QuickBites.app.mapper.FoodCategoryMapper;
import com.QuickBites.app.repositories.FoodCategoryRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly=true)
public class FoodCategoryService {
    private final FoodCategoryRepository categories;
    public FoodCategoryService(FoodCategoryRepository categories) { this.categories = categories; }

    FoodCategory require(Long id) {
        return categories.findById(id).orElseThrow(() -> new ResourceNotFoundException("Category not found."));
    }

    public Page<CategoryResponseDTO> list(Pageable page) { return categories.findAll(page).map(FoodCategoryMapper::toDto); }
    public CategoryResponseDTO get(Long id) { return FoodCategoryMapper.toDto(require(id)); }

    @Transactional
    @PreAuthorize("#id == null ? hasAuthority('FOOD_CREATE') : hasAuthority('FOOD_UPDATE')")
    public CategoryResponseDTO save(Long id, CreateFoodCategoryDTO body) {
        FoodCategory category = id == null ? new FoodCategory() : require(id);
        category.setName(body.name().strip());
        category.setDescription(body.description());
        category.setImageUrl(body.imageUrl());
        category.setActive(body.active());
        return FoodCategoryMapper.toDto(categories.save(category));
    }

    @Transactional @PreAuthorize("hasAuthority('FOOD_DELETE')")
    public void delete(Long id) { categories.delete(require(id)); }
}
