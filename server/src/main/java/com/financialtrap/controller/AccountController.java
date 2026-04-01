package com.financialtrap.controller;

import com.financialtrap.dto.AccountDTO;
import com.financialtrap.model.Account;
import com.financialtrap.repository.AccountRepository;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api/accounts")
public class AccountController {

    private final AccountRepository accountRepository;

    private static final String[] DEFAULT_COLORS = {
            "#00d4aa", "#8b5cf6", "#f59e0b", "#ef4444", "#3b82f6",
            "#ec4899", "#06b6d4", "#10b981", "#f97316", "#6366f1"
    };

    public AccountController(AccountRepository accountRepository) {
        this.accountRepository = accountRepository;
    }

    @GetMapping
    public List<AccountDTO> listAccounts() {
        return accountRepository.findAll().stream()
                .map(AccountDTO::fromEntity)
                .toList();
    }

    @PostMapping
    public ResponseEntity<AccountDTO> createAccount(@Valid @RequestBody AccountDTO dto) {
        Account account = new Account();
        account.setBankName(dto.bankName());
        account.setAccountType(dto.accountType());
        account.setNickname(dto.nickname());
        account.setLastFourDigits(dto.lastFourDigits());
        account.setColor(dto.color() != null ? dto.color() :
                DEFAULT_COLORS[(int)(accountRepository.count() % DEFAULT_COLORS.length)]);

        Account saved = accountRepository.save(account);
        return ResponseEntity.status(HttpStatus.CREATED).body(AccountDTO.fromEntity(saved));
    }

    @GetMapping("/{id}")
    public AccountDTO getAccount(@PathVariable Long id) {
        Account account = accountRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Account not found"));
        return AccountDTO.fromEntity(account);
    }

    @PutMapping("/{id}")
    public AccountDTO updateAccount(@PathVariable Long id, @Valid @RequestBody AccountDTO dto) {
        Account account = accountRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Account not found"));
        account.setBankName(dto.bankName());
        account.setAccountType(dto.accountType());
        account.setNickname(dto.nickname());
        account.setLastFourDigits(dto.lastFourDigits());
        if (dto.color() != null) account.setColor(dto.color());
        return AccountDTO.fromEntity(accountRepository.save(account));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteAccount(@PathVariable Long id) {
        if (!accountRepository.existsById(id)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Account not found");
        }
        accountRepository.deleteById(id);
        return ResponseEntity.noContent().build();
    }
}
