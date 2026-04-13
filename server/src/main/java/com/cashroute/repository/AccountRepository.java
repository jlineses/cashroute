package com.cashroute.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.cashroute.model.Account;

import java.util.List;

public interface AccountRepository extends JpaRepository<Account, Long> {
    List<Account> findAllByOrderByCreatedAtAsc();
}
