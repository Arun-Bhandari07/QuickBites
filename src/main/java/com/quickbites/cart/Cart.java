package com.quickbites.cart;
import com.quickbites.identity.User;
import com.quickbites.shared.BaseEntity;

import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OneToOne;

@Entity
public class Cart extends BaseEntity {

	@Id
	@GeneratedValue(strategy=GenerationType.IDENTITY)
	private Long id;


	@OneToMany
	(mappedBy="cart", cascade=CascadeType.ALL, orphanRemoval=true)
	private List<CartItem> items = new ArrayList<>();

	@OneToOne
	@JoinColumn(name="user_id", nullable=false, unique=true)
	private User user;


	public Long getId() {
		return id;
	}

	public void setId(Long id) {
		this.id = id;
	}

	public List<CartItem> getItem() {
		return items;
	}

	public void setItem(List<CartItem> items) {
		this.items = items;
	}

	public User getUser() {
		return user;
	}

	public void setUser(User user) {
		this.user = user;
	}



}
