package com.quickbites.ordering;


import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record OrderResponseDTO(Long orderId, BigDecimal totalAmount, Instant createdAt, OrderStatus orderStatus,
                               PaymentMethod paymentMethod, BigDecimal deliveryFee, Instant expiresAt,
                               String deliveryAddress, String specialInstructions, List<OrderItemResponseDTO> items) {}
