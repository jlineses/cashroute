package com.financialtrap.repository;

import com.financialtrap.model.TransferLink;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface TransferLinkRepository extends JpaRepository<TransferLink, Long> {
    List<TransferLink> findByStatus(TransferLink.TransferStatus status);
    List<TransferLink> findByDebitTransactionIdOrCreditTransactionId(Long debitId, Long creditId);
}
