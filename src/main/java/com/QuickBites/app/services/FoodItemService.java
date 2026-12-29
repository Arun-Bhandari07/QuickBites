package com.QuickBites.app.services;

import com.QuickBites.app.DTO.*;
import com.QuickBites.app.Exception.ResourceNotFoundException;
import com.QuickBites.app.entities.FoodItem;
import com.QuickBites.app.mapper.FoodItemMapper;
import com.QuickBites.app.repositories.FoodItemRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly=true)
public class FoodItemService {
    private final FoodItemRepository items;
    private final FoodCategoryService categories;

    public FoodItemService(FoodItemRepository items, FoodCategoryService categories) {
        this.items = items;
        this.categories = categories;
    }

    FoodItem require(Long id) {
        return items.findById(id).orElseThrow(() -> new ResourceNotFoundException("Food item not found."));
    }

    public Page<FoodItemResponseDTO> list(Pageable page) { return items.findAll(page).map(FoodItemMapper::toDto); }
    public FoodItemResponseDTO get(Long id) { return FoodItemMapper.toDto(require(id)); }

    @Transactional
    @PreAuthorize("#id == null ? hasAuthority('FOOD_CREATE') : hasAuthority('FOOD_UPDATE')")
    public FoodItemResponseDTO save(Long id, CreateFoodItemDTO body) {
        FoodItem item = id == null ? new FoodItem() : require(id);
        item.setName(body.name().strip());
        item.setDescription(body.description());
        item.setImageUrl(body.imageUrl());
        item.setPrice(body.price());
        item.setIsActive(body.active());
        item.setCategory(categories.require(body.categoryId()));
        return FoodItemMapper.toDto(items.save(item));
    }

    @Transactional @PreAuthorize("hasAuthority('FOOD_DELETE')")
    public void delete(Long id) { items.delete(require(id)); }
}
