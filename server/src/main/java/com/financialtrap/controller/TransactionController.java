package com.financialtrap.controller;

import com.financialtrap.dto.TransactionDTO;
import com.financialtrap.model.Transaction;
import com.financialtrap.repository.TransactionRepository;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/transactions")
public class TransactionController {

    private final TransactionRepository transactionRepository;

    public TransactionController(TransactionRepository transactionRepository) {
        this.transactionRepository = transactionRepository;
    }

    @GetMapping
    public List<TransactionDTO> listTransactions(
            @RequestParam(required = false) Long accountId,
            @RequestParam(required = false) String category) {
        List<Transaction> transactions;
        if (accountId != null) {
            transactions = transactionRepository.findByAccountIdOrderByTransactionDateDesc(accountId);
        } else {
            transactions = transactionRepository.findAllByOrderByTransactionDateDesc();
        }

        if (category != null && !category.isBlank()) {
            transactions = transactions.stream()
                    .filter(t -> category.equalsIgnoreCase(t.getCategory()))
                    .toList();
        }

        return transactions.stream().map(TransactionDTO::fromEntity).toList();
    }

    @GetMapping("/duplicates")
    public List<TransactionDTO> listDuplicates() {
        return transactionRepository.findUnreviewedDuplicates().stream()
                .map(TransactionDTO::fromEntity)
                .toList();
    }

    @PatchMapping("/{id}")
    public TransactionDTO updateCategory(@PathVariable Long id, @RequestBody Map<String, String> body) {
        Transaction tx = transactionRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (body.containsKey("category")) {
            tx.setCategory(body.get("category"));
            tx.setUserOverridden(true);
        }
        return TransactionDTO.fromEntity(transactionRepository.save(tx));
    }

    @PatchMapping("/{id}/resolve-duplicate")
    public TransactionDTO resolveDuplicate(@PathVariable Long id, @RequestBody Map<String, String> body) {
        Transaction tx = transactionRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        String action = body.get("action"); // "keep" or "discard"
        tx.setDuplicateReviewed(true);
        if ("discard".equalsIgnoreCase(action)) {
            transactionRepository.delete(tx);
            return null;
        }
        tx.setDuplicateOfId(null); // Clear duplicate flag
        return TransactionDTO.fromEntity(transactionRepository.save(tx));
    }
}
