package com.quickbites.catalog;


import java.math.BigDecimal;

public record FoodItemResponseDTO(Long id, String name, String description, String imageUrl,
                                  boolean active, BigDecimal price, Long categoryId) {}
