package com.QuickBites.app.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

import com.QuickBites.app.entities.FoodVariant;

@Repository
public interface FoodVariantRepository extends JpaRepository<FoodVariant,Long> {
	@EntityGraph(attributePaths={"foodItem", "foodItem.category"})
	Page<FoodVariant> findAll(Pageable page);
}
