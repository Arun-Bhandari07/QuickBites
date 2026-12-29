package com.QuickBites.app.DTO;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public class AddToCartRequest {

	@NotNull(message="Invalid addition of food Item with no id")
	private Long foodItemId;
	
	@NotNull
	private Long foodVariantId;
	
	
	@Min(1) @Max(10)
	private  int quantity;
	
	public Long getFoodItemId() {
		return foodItemId;
	}
	public void setFoodItemId(Long foodItemId) {
		this.foodItemId = foodItemId;
	}
	public Long getFoodVariantId() {
		return foodVariantId;
	}
	public void setFoodVariantId(Long foodVariantId) {
		this.foodVariantId = foodVariantId;
	}
	public int getQuantity() {
		return quantity;
	}
	public void setQuantity(int quantity) {
		this.quantity = quantity;
	}
	
	
}
