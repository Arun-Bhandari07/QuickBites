package com.QuickBites.app.services;

import com.QuickBites.app.DTO.*;
import com.QuickBites.app.Exception.*;
import com.QuickBites.app.entities.*;
import com.QuickBites.app.enums.OrderStatus;
import com.QuickBites.app.repositories.*;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly=true)
public class OrderService {
    private final OrderRepository orderRepo;
    private final CartRepository cartRepo;
    private final AddressRepository addressRepo;

    public OrderService(OrderRepository orderRepo, CartRepository cartRepo, AddressRepository addressRepo) {
        this.orderRepo = orderRepo;
        this.cartRepo = cartRepo;
        this.addressRepo = addressRepo;
    }

    @Transactional
    public OrderResponseDTO placeOrder(PlaceOrderRequestDTO request, String username) {
        Address address = addressRepo.findByIdAndUserUserName(request.addressId(), username)
                .orElseThrow(() -> new ResourceNotFoundException("Address not found."));
        Cart cart = cartRepo.fetchCartWithItems(username).filter(c -> !c.getItem().isEmpty())
                .orElseThrow(() -> new BadRequestException("Cart is empty."));
        Order order = new Order();
        order.setUser(cart.getUser());
        order.setDeliveryAddress(address.getFullAddress());
        order.setSpecialInstructions(request.specialInstructions());
        for (CartItem item : cart.getItem()) {
            CartService.checkAvailable(item.getFoodItem());
            order.addItem(item);
        }
        cart.getItem().clear();
        return convertToResponseDTO(orderRepo.save(order));
    }

    public Page<OrderResponseDTO> getOrdersForUser(String username, Pageable page) {
        return orderRepo.findByUserUserName(username, page).map(this::convertToResponseDTO);
    }

    private Order owned(Long id, String username) {
        return orderRepo.findByIdAndUserUserName(id, username)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found."));
    }

    public OrderResponseDTO getOrderByIdForUser(Long id, String username) {
        return convertToResponseDTO(owned(id, username));
    }

    @Transactional
    public OrderResponseDTO cancelOrder(Long id, String username) {
        Order order = owned(id, username);
        if (order.getOrderStatus() != OrderStatus.PLACED) {
            throw new BadRequestException("Only newly placed orders can be cancelled.");
        }
        order.setOrderStatus(OrderStatus.CANCELLED);
        return convertToResponseDTO(order);
    }

    OrderResponseDTO convertToResponseDTO(Order order) {
        var items = order.getItems().stream().map(item -> new OrderItemResponseDTO(item.getId(), item.getFoodName(),
                item.getVariantName(), item.getQuantity(), item.getPriceAtPurchase())).toList();
        return new OrderResponseDTO(order.getId(), order.getTotalAmount(), order.getCreatedAt(), order.getOrderStatus(),
                order.getDeliveryAddress(), order.getSpecialInstructions(), items);
    }
}
