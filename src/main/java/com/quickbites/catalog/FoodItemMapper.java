package com.quickbites.catalog;



public class FoodItemMapper {
    public static FoodItemResponseDTO toDto(FoodItem item) {
        return new FoodItemResponseDTO(item.getId(), item.getName(), item.getDescription(), item.getImageUrl(),
                item.getIsActive(), item.getPrice(), item.getCategory().getId());
    }
}
