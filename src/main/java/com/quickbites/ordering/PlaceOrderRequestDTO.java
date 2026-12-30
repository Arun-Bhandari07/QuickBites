package com.quickbites.ordering;

import jakarta.validation.constraints.*;

public record PlaceOrderRequestDTO(@NotNull @Positive Long addressId, @Size(max=255) String specialInstructions,
                                   @NotNull PaymentMethod paymentMethod) {}
