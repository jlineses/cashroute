package com.cashroute.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.cashroute.model.CategoryRule;

import java.util.List;

public interface CategoryRuleRepository extends JpaRepository<CategoryRule, Long> {
    List<CategoryRule> findAllByOrderByPriorityDesc();
}
