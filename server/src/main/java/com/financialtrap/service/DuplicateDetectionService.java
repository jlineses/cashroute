package com.financialtrap.service;

import com.financialtrap.model.Transaction;
import com.financialtrap.repository.TransactionRepository;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.HexFormat;
import java.util.List;

@Service
public class DuplicateDetectionService {

    private final TransactionRepository transactionRepository;

    public DuplicateDetectionService(TransactionRepository transactionRepository) {
        this.transactionRepository = transactionRepository;
    }

    public String computeFingerprint(LocalDate date, LocalTime time, String description,
                                      BigDecimal amount, Transaction.TransactionType type) {
        String timeComponent = time != null ? time.toString() : "NO_TIME";
        String descComponent = description != null ? description.toUpperCase().trim().replaceAll("\\s+", " ") : "NO_DESC";
        String normalized = String.join("|",
                date.toString(),
                timeComponent,
                descComponent,
                amount.toPlainString(),
                type.name()
        );

        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(normalized.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (Exception e) {
            throw new RuntimeException("SHA-256 not available", e);
        }
    }

    public Long findExistingDuplicate(String fingerprint, Long accountId, Long uploadId) {
        List<Transaction> existing = transactionRepository.findByFingerprintAndAccount(fingerprint, accountId);
        for (Transaction t : existing) {
            if (!t.getUploadId().equals(uploadId)) {
                return t.getId(); // Found duplicate from a different upload
            }
        }
        return null;
    }
}
