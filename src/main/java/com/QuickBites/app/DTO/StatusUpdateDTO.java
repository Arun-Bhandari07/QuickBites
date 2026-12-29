package com.QuickBites.app.DTO;

import com.QuickBites.app.enums.OrderStatus;
import jakarta.validation.constraints.NotNull;

public record StatusUpdateDTO(@NotNull OrderStatus status) {}
