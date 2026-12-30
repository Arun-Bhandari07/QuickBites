package com.quickbites.ordering;
import com.quickbites.shared.BadRequestException;
import com.quickbites.shared.ResourceNotFoundException;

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
        return orders.findByOrderStatusIn(java.util.List.of(OrderStatus.CONFIRMED,OrderStatus.PREPARING,OrderStatus.READY),page)
                .map(orderService::convertToResponseDTO);
    }

    @Transactional
    public OrderResponseDTO updateKitchenStatus(Long id, OrderStatus next) {
        if (next != OrderStatus.PREPARING && next != OrderStatus.READY)
            throw new BadRequestException("Kitchen staff can only prepare or mark ready.");
        var order = orderService.lock(id);
        orderService.change(order, next);
        return orderService.convertToResponseDTO(order);
    }
}
