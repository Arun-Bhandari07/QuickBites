package com.QuickBites.app.mapper;

import com.QuickBites.app.DTO.FoodVariantResponseDTO;
import com.QuickBites.app.entities.FoodVariant;

public class FoodVariantMapper {
    public static FoodVariantResponseDTO toDto(FoodVariant v) {
        return new FoodVariantResponseDTO(v.getId(), v.getName(), v.getPrice(), v.getFoodItem().getId());
    }
}
