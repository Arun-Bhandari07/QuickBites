package com.quickbites.catalog;


import jakarta.validation.constraints.*;

public record CreateFoodCategoryDTO(@NotBlank @Size(max=100) String name, @Size(max=255) String description,
                                    @Size(max=500) String imageUrl, @NotNull Boolean active) {}
