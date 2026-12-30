package com.quickbites.catalog;


import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FoodItemRepository extends JpaRepository<FoodItem,Long> {
    @EntityGraph(attributePaths="category")
    Page<FoodItem> findAll(Pageable page);
}
