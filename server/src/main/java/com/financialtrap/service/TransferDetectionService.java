package com.financialtrap.service;

import com.financialtrap.model.Transaction;
import com.financialtrap.model.TransferLink;
import com.financialtrap.repository.TransactionRepository;
import com.financialtrap.repository.TransferLinkRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;

@Service
public class TransferDetectionService {

    private static final Logger log = LoggerFactory.getLogger(TransferDetectionService.class);
    
    // Configurable window
    private static final int ACCOUNT_TRANSFER_WINDOW_DAYS = 2;

    private final TransactionRepository transactionRepository;
    private final TransferLinkRepository transferLinkRepository;

    public TransferDetectionService(TransactionRepository transactionRepository, TransferLinkRepository transferLinkRepository) {
        this.transactionRepository = transactionRepository;
        this.transferLinkRepository = transferLinkRepository;
    }

    /**
     * Detect transfers for a newly added transaction.
     * @return Number of suggested transfer links created.
     */
    public int detectTransfersFor(Transaction transaction) {
        // Only look for transfers for new, non-setup transactions
        if (transaction.getDuplicateOfId() != null) {
            return 0; // Don't match against duplicates
        }

        LocalDate start = transaction.getTransactionDate().minusDays(ACCOUNT_TRANSFER_WINDOW_DAYS);
        LocalDate end = transaction.getTransactionDate().plusDays(ACCOUNT_TRANSFER_WINDOW_DAYS);
        Transaction.TransactionType oppositeType = transaction.getTransactionType() == Transaction.TransactionType.DEBIT 
                ? Transaction.TransactionType.CREDIT : Transaction.TransactionType.DEBIT;

        List<Transaction> potentialMatches = transactionRepository.findPotentialTransferMatches(
                transaction.getAccountId(), start, end, transaction.getAmount(), oppositeType
        );

        int count = 0;
        for (Transaction potentialMatch : potentialMatches) {
            // Make sure the opposite transaction isn't already linked to something else
            List<TransferLink> existingLinks = transferLinkRepository.findByDebitTransactionIdOrCreditTransactionId(
                    potentialMatch.getId(), potentialMatch.getId());
            
            if (existingLinks.isEmpty()) {
                TransferLink link = new TransferLink();
                if (transaction.getTransactionType() == Transaction.TransactionType.DEBIT) {
                    link.setDebitTransactionId(transaction.getId());
                    link.setCreditTransactionId(potentialMatch.getId());
                } else {
                    link.setDebitTransactionId(potentialMatch.getId());
                    link.setCreditTransactionId(transaction.getId());
                }
                
                link.setStatus(TransferLink.TransferStatus.SUGGESTED);
                
                // Calculate basic score
                int score = 50; 
                if (transaction.getTransactionDate().equals(potentialMatch.getTransactionDate())) {
                    score += 30; // same day
                }
                link.setMatchScore(score);
                
                transferLinkRepository.save(link);
                log.info("Detected suggested transfer between tx {} and tx {}", link.getDebitTransactionId(), link.getCreditTransactionId());
                count++;
            }
        }
        return count;
    }
}
