package com.financialtrap.repository;

import com.financialtrap.model.Account;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface AccountRepository extends JpaRepository<Account, Long> {
    List<Account> findAllByOrderByCreatedAtAsc();
}
