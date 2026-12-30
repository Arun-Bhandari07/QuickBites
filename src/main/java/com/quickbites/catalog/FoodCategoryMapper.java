package com.quickbites.catalog;



public class FoodCategoryMapper {
    public static CategoryResponseDTO toDto(FoodCategory c) {
        return new CategoryResponseDTO(c.getId(), c.getName(), c.getDescription(), c.getImageUrl(), c.isActive());
    }
}
