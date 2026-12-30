package com.quickbites.catalog;



public class FoodVariantMapper {
    public static FoodVariantResponseDTO toDto(FoodVariant v) {
        return new FoodVariantResponseDTO(v.getId(), v.getName(), v.getPrice(), v.getFoodItem().getId());
    }
}
