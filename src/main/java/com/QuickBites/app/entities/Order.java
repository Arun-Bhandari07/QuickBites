package com.QuickBites.app.entities;

import com.QuickBites.app.enums.OrderStatus;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import jakarta.persistence.*;
import org.hibernate.annotations.BatchSize;

@Entity
@Table(name = "orders")
public class Order extends BaseEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Version
    private long version;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private User user;
    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    @BatchSize(size = 50)
    private List<OrderItem> items = new ArrayList<>();
    private BigDecimal totalAmount = BigDecimal.ZERO;
    @Enumerated(EnumType.STRING)
    private OrderStatus orderStatus = OrderStatus.PLACED;
    private String deliveryAddress;
    private String specialInstructions;

    public void addItem(CartItem source) {
        OrderItem item = new OrderItem();
        item.setOrder(this);
        item.setFoodName(source.getFoodItem().getName());
        item.setVariantName(source.getVariant().getName());
        item.setPriceAtPurchase(source.getVariant().getPrice());
        item.setQuantity(source.getQuantity());
        items.add(item);
        totalAmount = totalAmount.add(item.getPriceAtPurchase().multiply(BigDecimal.valueOf(item.getQuantity())));
    }

    public Long getId() { return id; }
    public void setUser(User user) { this.user = user; }
    public List<OrderItem> getItems() { return items; }
    public BigDecimal getTotalAmount() { return totalAmount; }
    public OrderStatus getOrderStatus() { return orderStatus; }
    public void setOrderStatus(OrderStatus status) { orderStatus = status; }
    public String getDeliveryAddress() { return deliveryAddress; }
    public void setDeliveryAddress(String address) { deliveryAddress = address; }
    public String getSpecialInstructions() { return specialInstructions; }
    public void setSpecialInstructions(String instructions) { specialInstructions = instructions; }
}
