package com.quickbites.cart;


import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;


public interface CartItemRepository extends JpaRepository<CartItem,Long> {

	Optional<CartItem> findByCartIdAndFoodItemIdAndVariantId(Long cartId,Long foodItemId,Long VariantId);
		Optional<CartItem> findByIdAndCartUserUserName(Long id, String username);

		void deleteByCartId(Long cartId);
}
