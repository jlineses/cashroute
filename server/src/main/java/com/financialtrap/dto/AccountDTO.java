package com.financialtrap.dto;

import com.financialtrap.model.Account;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record AccountDTO(
        Long id,
        @NotBlank String bankName,
        @NotNull Account.AccountType accountType,
        @NotBlank String nickname,
        String lastFourDigits,
        String color,
        String createdAt
) {
    public static AccountDTO fromEntity(Account a) {
        return new AccountDTO(a.getId(), a.getBankName(), a.getAccountType(),
                a.getNickname(), a.getLastFourDigits(), a.getColor(),
                a.getCreatedAt() != null ? a.getCreatedAt().toString() : null);
    }
}
