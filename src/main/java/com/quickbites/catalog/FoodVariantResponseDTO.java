package com.quickbites.catalog;


import java.math.BigDecimal;

public record FoodVariantResponseDTO(Long id, String name, BigDecimal price, Long foodItemId) {}
