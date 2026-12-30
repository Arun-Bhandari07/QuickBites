package com.quickbites.catalog;


import jakarta.validation.constraints.*;
import java.math.BigDecimal;

public record CreateFoodItemDTO(@NotBlank @Size(max=100) String name, @Size(max=255) String description,
                                @Size(max=500) String imageUrl, @NotNull Boolean active,
                                @NotNull @Positive @Digits(integer=10, fraction=2) BigDecimal price,
                                @NotNull @Positive Long categoryId) {}
