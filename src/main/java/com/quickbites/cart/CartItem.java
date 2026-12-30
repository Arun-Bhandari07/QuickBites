package com.quickbites.cart;
import com.quickbites.catalog.FoodItem;
import com.quickbites.catalog.FoodVariant;
import com.quickbites.shared.BaseEntity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;

@Entity
public class CartItem extends BaseEntity {
	@Id
	@GeneratedValue(strategy=GenerationType.IDENTITY)
	private Long id;

	@ManyToOne
	@JoinColumn(name="food_item_id",nullable=false)
	private FoodItem foodItem;

	@ManyToOne
	@JoinColumn(name="variant_id",nullable=false)
	private FoodVariant variant;

	@ManyToOne
	@JoinColumn(name="cart_id" , nullable=false)
	private Cart cart;

	@Column(nullable=false)
	private int quantity;

	public Long getId() {
		return id;
	}

	public void setId(Long id) {
		this.id = id;
	}

	public FoodItem getFoodItem() {
		return foodItem;
	}

	public void setFoodItem(FoodItem foodItem) {
		this.foodItem = foodItem;
	}

	public FoodVariant getVariant() {
		return variant;
	}

	public void setVariant(FoodVariant variant) {
		this.variant = variant;
	}

	public Cart getCart() {
		return cart;
	}

	public void setCart(Cart cart) {
		this.cart = cart;
	}

	public int getQuantity() {
		return quantity;
	}

	public void setQuantity(int quantity) {
		this.quantity = quantity;
	}


}
