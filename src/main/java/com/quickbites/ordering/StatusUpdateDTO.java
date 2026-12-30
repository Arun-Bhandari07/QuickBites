package com.quickbites.ordering;


import jakarta.validation.constraints.NotNull;

public record StatusUpdateDTO(@NotNull OrderStatus status) {}
