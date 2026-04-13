package com.cashroute.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.cashroute.model.Transaction;

import java.time.LocalDate;
import java.util.List;

public interface TransactionRepository extends JpaRepository<Transaction, Long> {

       List<Transaction> findByAccountIdOrderByTransactionDateDesc(Long accountId);

       List<Transaction> findByUploadId(Long uploadId);

       List<Transaction> findAllByOrderByTransactionDateDesc();

       @Query("SELECT t FROM Transaction t WHERE t.hashFingerprint = :fingerprint AND t.accountId = :accountId")
       List<Transaction> findByFingerprintAndAccount(@Param("fingerprint") String fingerprint,
                     @Param("accountId") Long accountId);

       @Query("SELECT t FROM Transaction t WHERE t.duplicateOfId IS NOT NULL AND t.duplicateReviewed = false")
       List<Transaction> findUnreviewedDuplicates();

       @Query("SELECT t FROM Transaction t WHERE t.accountId != :accountId " +
                     "AND t.transactionDate BETWEEN :startDate AND :endDate " +
                     "AND t.amount = :amount AND t.transactionType = :type")
       List<Transaction> findPotentialTransferMatches(
                     @Param("accountId") Long accountId,
                     @Param("startDate") LocalDate startDate,
                     @Param("endDate") LocalDate endDate,
                     @Param("amount") java.math.BigDecimal amount,
                     @Param("type") Transaction.TransactionType type);

       @Query("SELECT t FROM Transaction t WHERE t.transactionDate BETWEEN :from AND :to ORDER BY t.transactionDate")
       List<Transaction> findByDateRange(@Param("from") LocalDate from, @Param("to") LocalDate to);

       @Query("SELECT t.category, SUM(t.amount) FROM Transaction t " +
                     "WHERE t.transactionType = 'DEBIT' AND t.transactionDate BETWEEN :from AND :to " +
                     "GROUP BY t.category ORDER BY SUM(t.amount)")
       List<Object[]> getCategorySummary(@Param("from") LocalDate from, @Param("to") LocalDate to);
}
