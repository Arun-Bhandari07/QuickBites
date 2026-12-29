package com.QuickBites.app.DTO;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

public record CartUpdateRequest(@Min(1) @Max(10) int quantity) {}
