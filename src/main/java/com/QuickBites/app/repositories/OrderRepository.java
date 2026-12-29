package com.QuickBites.app.repositories;

import com.QuickBites.app.entities.Order;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrderRepository extends JpaRepository<Order, Long> {
    Page<Order> findByUserUserName(String username, Pageable page);
    Optional<Order> findByIdAndUserUserName(Long orderId, String username);
}
