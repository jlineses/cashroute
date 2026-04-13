package com.cashroute.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.cashroute.model.Category;

import java.util.List;
import java.util.Optional;

public interface CategoryRepository extends JpaRepository<Category, Long> {
    List<Category> findAllByOrderBySortOrderAsc();

    Optional<Category> findByNameIgnoreCase(String name);
}
