package com.QuickBites.app.services;

import com.QuickBites.app.DTO.*;
import com.QuickBites.app.Exception.BadRequestException;
import com.QuickBites.app.Exception.ResourceNotFoundException;
import com.QuickBites.app.entities.FoodVariant;
import com.QuickBites.app.mapper.FoodVariantMapper;
import com.QuickBites.app.repositories.FoodVariantRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly=true)
public class FoodVariantService {
    private final FoodVariantRepository variants;
    private final FoodItemService items;

    public FoodVariantService(FoodVariantRepository variants, FoodItemService items) {
        this.variants = variants;
        this.items = items;
    }

    FoodVariant require(Long id) {
        return variants.findById(id).orElseThrow(() -> new ResourceNotFoundException("Variant not found."));
    }

    public Page<FoodVariantResponseDTO> list(Pageable page) { return variants.findAll(page).map(FoodVariantMapper::toDto); }
    public FoodVariantResponseDTO get(Long id) { return FoodVariantMapper.toDto(require(id)); }

    @Transactional
    @PreAuthorize("#id == null ? hasAuthority('FOOD_CREATE') : hasAuthority('FOOD_UPDATE')")
    public FoodVariantResponseDTO save(Long id, CreateFoodVariantDTO body) {
        FoodVariant variant = id == null ? new FoodVariant() : require(id);
        if (id != null && !variant.getFoodItem().getId().equals(body.foodItemId())) {
            throw new BadRequestException("A variant cannot move to another food item.");
        }
        variant.setFoodItem(items.require(body.foodItemId()));
        variant.setName(body.name().strip());
        variant.setPrice(body.price());
        return FoodVariantMapper.toDto(variants.save(variant));
    }

    @Transactional @PreAuthorize("hasAuthority('FOOD_DELETE')")
    public void delete(Long id) { variants.delete(require(id)); }
}
