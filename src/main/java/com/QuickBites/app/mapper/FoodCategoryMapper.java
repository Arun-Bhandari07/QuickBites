package com.QuickBites.app.mapper;

import com.QuickBites.app.DTO.CategoryResponseDTO;
import com.QuickBites.app.entities.FoodCategory;

public class FoodCategoryMapper {
    public static CategoryResponseDTO toDto(FoodCategory c) {
        return new CategoryResponseDTO(c.getId(), c.getName(), c.getDescription(), c.getImageUrl(), c.isActive());
    }
}
