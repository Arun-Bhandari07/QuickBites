package com.quickbites.ordering;


import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface OrderRepository extends JpaRepository<Order, Long> {
    @Query(value="select * from orders where id=:id for update", nativeQuery=true)
    Optional<Order> lock(long id);

    @Query(value="select o.* from orders o join _user u on u.id=o.user_id where u.user_name=:username and o.id=:id for update of o", nativeQuery=true)
    Optional<Order> lockOwned(long id, String username);
    Page<Order> findByUserUserName(String username, Pageable page);
    Page<Order> findByOrderStatusIn(java.util.Collection<OrderStatus> statuses, Pageable page);
    Optional<Order> findByIdAndUserUserName(Long orderId, String username);
}
