package com.financialtrap.service;

import com.financialtrap.adapter.AiAdapter;
import com.financialtrap.dto.AiParsedTransaction;
import com.financialtrap.dto.UploadResponseDTO;
import com.financialtrap.model.Transaction;
import com.financialtrap.model.Upload;
import com.financialtrap.repository.TransactionRepository;
import com.financialtrap.repository.UploadRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.UUID;

@Service
public class DocumentParserService {

    private static final Logger log = LoggerFactory.getLogger(DocumentParserService.class);

    private final AiAdapter aiAdapter;
    private final TransactionRepository transactionRepository;
    private final UploadRepository uploadRepository;
    private final DuplicateDetectionService deduplicationService;
    private final CategorizationService categorizationService;
    private final TransferDetectionService transferDetectionService;

    @Value("${financialtrap.uploads.path:./data/uploads}")
    private String uploadPath;

    public DocumentParserService(AiAdapter aiAdapter,
                                  TransactionRepository transactionRepository,
                                  UploadRepository uploadRepository,
                                  DuplicateDetectionService deduplicationService,
                                  CategorizationService categorizationService,
                                  TransferDetectionService transferDetectionService) {
        this.aiAdapter = aiAdapter;
        this.transactionRepository = transactionRepository;
        this.uploadRepository = uploadRepository;
        this.deduplicationService = deduplicationService;
        this.categorizationService = categorizationService;
        this.transferDetectionService = transferDetectionService;
    }

    public UploadResponseDTO processUpload(Long accountId, MultipartFile file) throws IOException {
        // Save file to disk
        String storedName = UUID.randomUUID() + "_" + file.getOriginalFilename();
        Path dir = Paths.get(uploadPath);
        Files.createDirectories(dir);
        Path filePath = dir.resolve(storedName);
        file.transferTo(filePath.toFile());

        // Create upload record
        Upload upload = new Upload();
        upload.setAccountId(accountId);
        upload.setFilename(storedName);
        upload.setOriginalName(file.getOriginalFilename());
        upload.setMimeType(file.getContentType());
        upload.setStatus(Upload.UploadStatus.PROCESSING);
        upload = uploadRepository.save(upload);

        try {
            // Extract text or images depending on the file type
            String text = null;
            List<byte[]> images = null;
            String mimeType = file.getContentType();
            
            if (mimeType != null && mimeType.equals("application/pdf")) {
                try (org.apache.pdfbox.pdmodel.PDDocument doc = org.apache.pdfbox.Loader.loadPDF(filePath.toFile())) {
                    org.apache.pdfbox.text.PDFTextStripper stripper = new org.apache.pdfbox.text.PDFTextStripper();
                    String extracted = stripper.getText(doc);
                    if (extracted != null && !extracted.isBlank()) {
                        text = extracted;
                    } else {
                        // PDF has no text (scanned), render pages as images
                        images = new java.util.ArrayList<>();
                        org.apache.pdfbox.rendering.PDFRenderer renderer = new org.apache.pdfbox.rendering.PDFRenderer(doc);
                        int pages = Math.min(doc.getNumberOfPages(), 3); // process up to 3 pages for performance
                        for (int i = 0; i < pages; i++) {
                            java.awt.image.BufferedImage img = renderer.renderImageWithDPI(i, 150);
                            java.io.ByteArrayOutputStream baos = new java.io.ByteArrayOutputStream();
                            javax.imageio.ImageIO.write(img, "png", baos);
                            images.add(baos.toByteArray());
                        }
                    }
                }
            } else {
                // Not a PDF, assume it's an image
                images = java.util.List.of(file.getBytes());
            }

            // Parse transactions via AI
            List<AiParsedTransaction> parsed = aiAdapter.parseTransactions(text, images);
            log.info("AI parsed {} transactions", parsed.size());

            // Store transactions with dedup
            int newCount = 0;
            int dupCount = 0;
            int transferCount = 0;
            for (AiParsedTransaction pt : parsed) {
                Transaction tx = mapToTransaction(pt, upload.getId(), accountId);
                Long existingId = deduplicationService.findExistingDuplicate(
                        tx.getHashFingerprint(), accountId, upload.getId());
                if (existingId != null) {
                    tx.setDuplicateOfId(existingId);
                    dupCount++;
                } else {
                    categorizationService.applyRules(tx);
                    newCount++;
                }
                tx = transactionRepository.save(tx);
                
                if (existingId == null) {
                    transferCount += transferDetectionService.detectTransfersFor(tx);
                }
            }

            upload.setStatus(Upload.UploadStatus.DONE);
            uploadRepository.save(upload);

            return new UploadResponseDTO(upload.getId(), "DONE", newCount, dupCount, transferCount,
                    "Processed " + parsed.size() + " transactions");
        } catch (Exception e) {
            log.error("Processing failed for upload {}", upload.getId(), e);
            upload.setStatus(Upload.UploadStatus.ERROR);
            upload.setErrorMessage(e.getMessage());
            uploadRepository.save(upload);
            return new UploadResponseDTO(upload.getId(), "ERROR", 0, 0, 0, e.getMessage());
        }
    }

    public UploadResponseDTO processText(Long accountId, String text) {
        Upload upload = new Upload();
        upload.setAccountId(accountId);
        upload.setFilename("text-input-" + UUID.randomUUID());
        upload.setOriginalName("text-input");
        upload.setMimeType("text/plain");
        upload.setStatus(Upload.UploadStatus.PROCESSING);
        upload = uploadRepository.save(upload);

        try {
            List<AiParsedTransaction> parsed = aiAdapter.parseTransactions(text, null);
            int newCount = 0;
            int dupCount = 0;
            int transferCount = 0;
            for (AiParsedTransaction pt : parsed) {
                Transaction tx = mapToTransaction(pt, upload.getId(), accountId);
                Long existingId = deduplicationService.findExistingDuplicate(
                        tx.getHashFingerprint(), accountId, upload.getId());
                if (existingId != null) {
                    tx.setDuplicateOfId(existingId);
                    dupCount++;
                } else {
                    categorizationService.applyRules(tx);
                    newCount++;
                }
                tx = transactionRepository.save(tx);
                
                if (existingId == null) {
                    transferCount += transferDetectionService.detectTransfersFor(tx);
                }
            }

            upload.setStatus(Upload.UploadStatus.DONE);
            uploadRepository.save(upload);
            return new UploadResponseDTO(upload.getId(), "DONE", newCount, dupCount, transferCount,
                    "Processed " + parsed.size() + " transactions");
        } catch (Exception e) {
            upload.setStatus(Upload.UploadStatus.ERROR);
            upload.setErrorMessage(e.getMessage());
            uploadRepository.save(upload);
            return new UploadResponseDTO(upload.getId(), "ERROR", 0, 0, 0, e.getMessage());
        }
    }

    private Transaction mapToTransaction(AiParsedTransaction pt, Long uploadId, Long accountId) {
        Transaction tx = new Transaction();
        tx.setUploadId(uploadId);
        tx.setAccountId(accountId);
        tx.setDescription(pt.description());
        tx.setAmount(pt.amount() != null ? pt.amount().abs() : BigDecimal.ZERO);
        tx.setCategory(pt.category());
        tx.setConfidence(pt.confidence());
        tx.setReferenceId(pt.referenceId() != null && !pt.referenceId().isBlank() ? pt.referenceId() : "N/A");

        // Parse date
        try {
            tx.setTransactionDate(LocalDate.parse(pt.date()));
        } catch (DateTimeParseException e) {
            tx.setTransactionDate(LocalDate.now());
        }

        // Parse optional time, default to MIDNIGHT
        tx.setTransactionTime(LocalTime.MIDNIGHT);
        if (pt.time() != null && !pt.time().isBlank()) {
            try {
                tx.setTransactionTime(LocalTime.parse(pt.time()));
            } catch (DateTimeParseException ignored) {}
        }

        // Parse type
        try {
            tx.setTransactionType(Transaction.TransactionType.valueOf(pt.type().toUpperCase()));
        } catch (Exception e) {
            tx.setTransactionType(Transaction.TransactionType.DEBIT);
        }

        // Compute fingerprint
        tx.setHashFingerprint(deduplicationService.computeFingerprint(
                tx.getTransactionDate(), tx.getTransactionTime(),
                tx.getDescription(), tx.getAmount(), tx.getTransactionType()));

        return tx;
    }
}
