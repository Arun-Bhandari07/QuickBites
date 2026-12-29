package com.QuickBites.app.DTO;

import com.QuickBites.app.enums.OrderStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record OrderResponseDTO(Long orderId, BigDecimal totalAmount, Instant createdAt, OrderStatus orderStatus,
                               String deliveryAddress, String specialInstructions, List<OrderItemResponseDTO> items) {}
