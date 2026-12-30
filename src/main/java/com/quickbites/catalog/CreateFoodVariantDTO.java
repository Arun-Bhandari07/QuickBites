package com.quickbites.catalog;


import jakarta.validation.constraints.*;
import java.math.BigDecimal;

public record CreateFoodVariantDTO(@NotBlank @Size(max=100) String name,
                                   @NotNull @Positive @Digits(integer=10, fraction=2) BigDecimal price,
                                   @NotNull @Positive Long foodItemId) {}
