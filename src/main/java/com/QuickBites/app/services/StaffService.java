package com.QuickBites.app.services;

import com.QuickBites.app.DTO.OrderResponseDTO;
import com.QuickBites.app.Exception.*;
import com.QuickBites.app.enums.OrderStatus;
import com.QuickBites.app.repositories.OrderRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StaffService {
    private final OrderRepository orders;
    private final OrderService orderService;

    public StaffService(OrderRepository orders, OrderService orderService) {
        this.orders = orders;
        this.orderService = orderService;
    }

    @Transactional(readOnly=true)
    public Page<OrderResponseDTO> list(Pageable page) {
        return orders.findAll(page).map(orderService::convertToResponseDTO);
    }

    @Transactional
    public OrderResponseDTO updateKitchenStatus(Long id, OrderStatus next) {
        var order = orders.findById(id).orElseThrow(() -> new ResourceNotFoundException("Order not found."));
        boolean allowed = switch (order.getOrderStatus()) {
            case PLACED -> next == OrderStatus.PREPARING;
            case PREPARING -> next == OrderStatus.READY;
            case READY -> next == OrderStatus.COMPLETED;
            default -> false;
        };
        if (!allowed) throw new BadRequestException("Invalid order status change.");
        order.setOrderStatus(next);
        return orderService.convertToResponseDTO(order);
    }
}
