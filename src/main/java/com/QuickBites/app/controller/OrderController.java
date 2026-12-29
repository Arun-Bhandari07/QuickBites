package com.QuickBites.app.controller;

import com.QuickBites.app.DTO.*;
import com.QuickBites.app.services.OrderService;
import com.QuickBites.app.utilities.Pages;
import jakarta.validation.Valid;
import org.springframework.data.web.PagedModel;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/orders")
public class OrderController {
    private final OrderService orders;
    public OrderController(OrderService orders) { this.orders = orders; }

    @GetMapping @PreAuthorize("hasAuthority('ORDER_READ_OWN')")
    public PagedModel<OrderResponseDTO> list(Authentication auth, @RequestParam(defaultValue="0") int page,
                                             @RequestParam(defaultValue="20") int size) {
        return new PagedModel<>(orders.getOrdersForUser(auth.getName(), Pages.byId(page, size)));
    }

    @GetMapping("/{id}") @PreAuthorize("hasAuthority('ORDER_READ_OWN')")
    public OrderResponseDTO get(@PathVariable Long id, Authentication auth) {
        return orders.getOrderByIdForUser(id, auth.getName());
    }

    @PostMapping @ResponseStatus(HttpStatus.CREATED) @PreAuthorize("hasAuthority('ORDER_CREATE')")
    public OrderResponseDTO placeOrder(@Valid @RequestBody PlaceOrderRequestDTO body, Authentication auth) {
        return orders.placeOrder(body, auth.getName());
    }

    @PostMapping("/{id}/cancellations") @PreAuthorize("hasAuthority('ORDER_CANCEL_OWN')")
    public OrderResponseDTO cancelOrder(@PathVariable Long id, Authentication auth) {
        return orders.cancelOrder(id, auth.getName());
    }
}
