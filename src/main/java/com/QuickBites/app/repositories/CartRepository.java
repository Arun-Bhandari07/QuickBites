package com.QuickBites.app.repositories;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.QuickBites.app.entities.Cart;

public interface CartRepository extends JpaRepository<Cart,Long>{
	@Query("select c from Cart c left join fetch c.items i left join fetch i.variant " +
			"left join fetch i.foodItem f left join fetch f.category where c.user.userName=:username")
	Optional<Cart> fetchCartWithItems(String username);
	Optional<Cart> findByUserUserName(String username);
}
