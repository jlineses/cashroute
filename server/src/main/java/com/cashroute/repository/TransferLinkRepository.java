package com.cashroute.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.cashroute.model.TransferLink;

import java.util.List;

public interface TransferLinkRepository extends JpaRepository<TransferLink, Long> {
    List<TransferLink> findByStatus(TransferLink.TransferStatus status);

    List<TransferLink> findByDebitTransactionIdOrCreditTransactionId(Long debitId, Long creditId);
}
