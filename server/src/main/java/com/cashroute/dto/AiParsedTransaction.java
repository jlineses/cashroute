package com.cashroute.dto;

import java.math.BigDecimal;

public record AiParsedTransaction(
                String date,
                String time,
                String description,
                BigDecimal amount,
                String type,
                String category,
                Float confidence,
                String referenceId) {
}
