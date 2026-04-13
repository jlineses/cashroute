package com.cashroute.controller;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import com.cashroute.dto.TransactionDTO;
import com.cashroute.model.Transaction;
import com.cashroute.model.TransferLink;
import com.cashroute.repository.TransactionRepository;
import com.cashroute.repository.TransferLinkRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/transfers")
public class TransferController {

    private final TransferLinkRepository transferLinkRepository;
    private final TransactionRepository transactionRepository;

    public TransferController(TransferLinkRepository transferLinkRepository,
            TransactionRepository transactionRepository) {
        this.transferLinkRepository = transferLinkRepository;
        this.transactionRepository = transactionRepository;
    }

    public record TransferSuggestionDTO(
            Long transferLinkId,
            TransactionDTO debitTransaction,
            TransactionDTO creditTransaction,
            int matchScore,
            String status) {
    }

    @GetMapping("/suggested")
    public List<TransferSuggestionDTO> getSuggestedTransfers() {
        return transferLinkRepository.findByStatus(TransferLink.TransferStatus.SUGGESTED).stream()
                .map(link -> {
                    Transaction debit = transactionRepository.findById(link.getDebitTransactionId()).orElse(null);
                    Transaction credit = transactionRepository.findById(link.getCreditTransactionId()).orElse(null);
                    if (debit == null || credit == null)
                        return null;
                    return new TransferSuggestionDTO(
                            link.getId(),
                            TransactionDTO.fromEntity(debit),
                            TransactionDTO.fromEntity(credit),
                            link.getMatchScore(),
                            link.getStatus().name());
                })
                .filter(java.util.Objects::nonNull)
                .collect(Collectors.toList());
    }

    @PatchMapping("/{id}")
    public void resolveTransferSuggestion(@PathVariable Long id, @RequestBody Map<String, String> body) {
        TransferLink link = transferLinkRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));

        String action = body.get("action");
        if ("CONFIRM".equalsIgnoreCase(action)) {
            link.setStatus(TransferLink.TransferStatus.USER_CONFIRMED);
        } else if ("REJECT".equalsIgnoreCase(action)) {
            link.setStatus(TransferLink.TransferStatus.USER_REJECTED);
        } else {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid action");
        }

        link.setReviewedAt(LocalDateTime.now());
        transferLinkRepository.save(link);

        if ("CONFIRM".equalsIgnoreCase(action)) {
            // Also optionally update categories for UI display purposes
            transactionRepository.findById(link.getDebitTransactionId()).ifPresent(t -> {
                t.setCategory("Transfer");
                transactionRepository.save(t);
            });
            transactionRepository.findById(link.getCreditTransactionId()).ifPresent(t -> {
                t.setCategory("Transfer");
                transactionRepository.save(t);
            });
        }
    }
}
