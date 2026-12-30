package com.quickbites.ordering;
import com.quickbites.cart.CartService.Line;
import com.quickbites.shared.Conflict;
import java.time.Instant;
import com.quickbites.identity.User;
import com.quickbites.shared.BaseEntity;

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
    private OrderStatus orderStatus;
    @Enumerated(EnumType.STRING)
    private PaymentMethod paymentMethod;
    private Instant expiresAt;
    private BigDecimal deliveryFee;
    private Double latitude, longitude;
    private String deliveryAddress;
    private String specialInstructions;

    void addItem(Line source) {
        OrderItem item = new OrderItem();
        item.setOrder(this);
        item.setFoodName(source.food());
        item.setVariantName(source.variant());
        item.setPriceAtPurchase(source.price());
        item.setQuantity(source.quantity());
        items.add(item);
        totalAmount = totalAmount.add(item.getPriceAtPurchase().multiply(BigDecimal.valueOf(item.getQuantity())));
    }

    public Long getId() { return id; }
    public void setUser(User user) { this.user = user; }
    public List<OrderItem> getItems() { return items; }
    public BigDecimal getTotalAmount() { return totalAmount; }
    public OrderStatus getOrderStatus() { return orderStatus; }
    void place(PaymentMethod method, PaymentPlan.Terms terms, BigDecimal fee, Double lat, Double lon) {
        deliveryFee = fee;
        totalAmount = totalAmount.add(fee);
        latitude = lat;
        longitude = lon;
        paymentMethod = method;
        orderStatus = terms.initialState();
        expiresAt = terms.expiresAt();
    }

    void advance(OrderStatus target) {
        if (!orderStatus.allows(target)) throw new Conflict("INVALID_TRANSITION", "Order cannot make this transition.");
        orderStatus = target;
    }
    public BigDecimal getDeliveryFee() { return deliveryFee; }
    public PaymentMethod getPaymentMethod() { return paymentMethod; }
    public Instant getExpiresAt() { return expiresAt; }
    public String getDeliveryAddress() { return deliveryAddress; }
    public void setDeliveryAddress(String address) { deliveryAddress = address; }
    public String getSpecialInstructions() { return specialInstructions; }
    public void setSpecialInstructions(String instructions) { specialInstructions = instructions; }
}
