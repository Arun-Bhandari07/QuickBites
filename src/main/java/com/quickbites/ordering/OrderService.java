package com.quickbites.ordering;

import com.quickbites.events.Outbox;
import com.quickbites.inventory.Inventory;
import com.quickbites.shared.*;
import java.time.Instant;
import org.springframework.data.domain.AuditorAware;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly=true)
public class OrderService {
    private final OrderRepository orders;
    private final JdbcTemplate db;
    private final AuditorAware<String> actor;
    private final Inventory inventory;
    private final Outbox events;

    OrderService(OrderRepository orders, JdbcTemplate db, AuditorAware<String> actor, Inventory inventory, Outbox events) {
        this.orders = orders;
        this.db = db;
        this.actor = actor;
        this.inventory = inventory;
        this.events = events;
    }

    public Page<OrderResponseDTO> getOrdersForUser(String username, Pageable page) {
        return orders.findByUserUserName(username, page).map(this::convertToResponseDTO);
    }

    private Order owned(Long id, String username) {
        return orders.findByIdAndUserUserName(id, username).orElseThrow(() -> new ResourceNotFoundException("Order not found."));
    }

    public OrderResponseDTO getOrderByIdForUser(Long id, String username) { return convertToResponseDTO(owned(id, username)); }

    public Object history(Long id, String username) {
        owned(id,username);
        return db.queryForList("select status,occurred_at from order_history where order_id=? order by id", id);
    }

    @Transactional
    public OrderResponseDTO cancelOrder(Long id, String username) {
        var order = orders.lockOwned(id, username).orElseThrow(() -> new ResourceNotFoundException("Order not found."));
        change(order, OrderStatus.CANCELLED);
        return convertToResponseDTO(order);
    }

    @Transactional
    public void transition(long id, OrderStatus next) { change(lock(id), next); }

    Order lock(long id) {
        return orders.lock(id).orElseThrow(() -> new ResourceNotFoundException("Order not found."));
    }

    void change(Order order, OrderStatus next) {
        order.advance(next);
        if (next == OrderStatus.CANCELLED || next == OrderStatus.EXPIRED) {
            inventory.release(order.getId());
            db.update("""
                    update payment set status=case when status='PAID' then 'REFUND_PENDING' else 'VOID' end,
                    client_secret=null,updated_at=now() where order_id=? and status in ('PAID','DUE','PENDING')
                    """, order.getId());
            if (order.getPaymentMethod()==PaymentMethod.STRIPE) events.publish("PAYMENT_RECONCILE",order.getId());
        }
        record(order);
    }

    void record(Order order) {
        String state = order.getOrderStatus().name();
        db.update("insert into order_history(order_id,status,actor) values (?,?,?)",order.getId(),state,actor.getCurrentAuditor().orElse("system"));
        events.publish("ORDER_" + state, order.getId());
        if (order.getOrderStatus()==OrderStatus.AWAITING_PAYMENT) events.publish("PAYMENT_CREATE",order.getId());
        if (order.getOrderStatus()==OrderStatus.READY) events.publish("DISPATCH",order.getId());
    }

    @Transactional
    public boolean confirmBeforeDeadline(long id) {
        var order = lock(id);
        boolean expired = !order.getExpiresAt().isAfter(Instant.now());
        change(order, expired ? OrderStatus.EXPIRED : OrderStatus.CONFIRMED);
        return !expired;
    }

    @Transactional
    public void expire(long id) {
        var order = lock(id);
        if (order.getOrderStatus()==OrderStatus.AWAITING_PAYMENT && !order.getExpiresAt().isAfter(Instant.now()))
            change(order, OrderStatus.EXPIRED);
    }

    OrderResponseDTO convertToResponseDTO(Order order) {
        var items = order.getItems().stream().map(item -> new OrderItemResponseDTO(item.getId(), item.getFoodName(),
                item.getVariantName(), item.getQuantity(), item.getPriceAtPurchase())).toList();
        return new OrderResponseDTO(order.getId(), order.getTotalAmount(), order.getCreatedAt(), order.getOrderStatus(),
                order.getPaymentMethod(), order.getDeliveryFee(), order.getExpiresAt(), order.getDeliveryAddress(),
                order.getSpecialInstructions(), items);
    }
}
