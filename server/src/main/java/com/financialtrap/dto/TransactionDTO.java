package com.financialtrap.dto;

import com.financialtrap.model.Transaction;

import java.math.BigDecimal;

public record TransactionDTO(
        Long id,
        Long uploadId,
        Long accountId,
        String transactionDate,
        String transactionTime,
        String description,
        BigDecimal amount,
        String currency,
        String transactionType,
        String category,
        Float confidence,
        String hashFingerprint,
        Long duplicateOfId,
        boolean duplicateReviewed,
        boolean userOverridden,
        String createdAt,
        String referenceId
) {
    public static TransactionDTO fromEntity(Transaction t) {
        return new TransactionDTO(
                t.getId(), t.getUploadId(), t.getAccountId(),
                t.getTransactionDate().toString(),
                t.getTransactionTime() != null ? t.getTransactionTime().toString() : null,
                t.getDescription(), t.getAmount(), t.getCurrency(),
                t.getTransactionType().name(), t.getCategory(), t.getConfidence(),
                t.getHashFingerprint(), t.getDuplicateOfId(),
                t.isDuplicateReviewed(), t.isUserOverridden(),
                t.getCreatedAt() != null ? t.getCreatedAt().toString() : null,
                t.getReferenceId()
        );
    }
}
