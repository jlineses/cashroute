package com.financialtrap.controller;

import com.financialtrap.dto.UploadResponseDTO;
import com.financialtrap.service.DocumentParserService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Map;

@RestController
@RequestMapping("/api/accounts/{accountId}")
public class UploadController {

    private final DocumentParserService documentParserService;

    public UploadController(DocumentParserService documentParserService) {
        this.documentParserService = documentParserService;
    }

    @PostMapping("/upload")
    public ResponseEntity<UploadResponseDTO> uploadFile(
            @PathVariable Long accountId,
            @RequestParam("file") MultipartFile file) throws IOException {
        UploadResponseDTO response = documentParserService.processUpload(accountId, file);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/upload/text")
    public ResponseEntity<UploadResponseDTO> uploadText(
            @PathVariable Long accountId,
            @RequestBody Map<String, String> body) {
        String text = body.get("text");
        if (text == null || text.isBlank()) {
            return ResponseEntity.badRequest().body(
                    new UploadResponseDTO(null, "ERROR", 0, 0, 0, "Text content is required"));
        }
        UploadResponseDTO response = documentParserService.processText(accountId, text);
        return ResponseEntity.ok(response);
    }
}
