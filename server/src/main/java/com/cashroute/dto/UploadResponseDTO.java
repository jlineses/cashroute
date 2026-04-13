package com.cashroute.dto;

public record UploadResponseDTO(
                Long uploadId,
                String status,
                int newCount,
                int duplicateCount,
                int transferCount,
                String message) {
}
