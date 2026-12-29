package com.QuickBites.app.mapper;

import com.QuickBites.app.DTO.FoodItemResponseDTO;
import com.QuickBites.app.entities.FoodItem;

public class FoodItemMapper {
    public static FoodItemResponseDTO toDto(FoodItem item) {
        return new FoodItemResponseDTO(item.getId(), item.getName(), item.getDescription(), item.getImageUrl(),
                item.getIsActive(), item.getPrice(), item.getCategory().getId());
    }
}
