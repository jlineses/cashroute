package com.cashroute.service;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import com.cashroute.adapter.AiAdapter;
import com.cashroute.adapter.GlmOcrAdapter;
import com.cashroute.adapter.OcrAdapter;
import com.cashroute.config.AiConfig;
import com.cashroute.dto.AiParsedTransaction;
import com.cashroute.dto.UploadResponseDTO;
import com.cashroute.model.Transaction;
import com.cashroute.model.Upload;
import com.cashroute.repository.TransactionRepository;
import com.cashroute.repository.UploadRepository;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class DocumentParserService {

    private static final Logger log = LoggerFactory.getLogger(DocumentParserService.class);

    /**
     * DPI used when rendering PDF pages to PNG images.
     * 200 DPI gives a good balance of OCR accuracy vs. payload size.
     * The old value was 150; bumping to 200 improves OCR on small text.
     */
    private static final float PDF_RENDER_DPI = 200f;

    /** Maximum pages rendered per PDF to prevent OOM on very large documents. */
    private static final int PDF_MAX_PAGES = 20;

    private final OcrAdapter glmOcrAdapter;
    private final AiAdapter ollamaAdapter;
    private final AiConfig aiConfig;
    private final TransactionRepository transactionRepository;
    private final UploadRepository uploadRepository;
    private final DuplicateDetectionService deduplicationService;
    private final CategorizationService categorizationService;
    private final TransferDetectionService transferDetectionService;

    @Value("${cashroute.uploads.path:./data/uploads}")
    private String uploadPath;

    public DocumentParserService(GlmOcrAdapter glmOcrAdapter,
            AiAdapter ollamaAdapter,
            AiConfig aiConfig,
            TransactionRepository transactionRepository,
            UploadRepository uploadRepository,
            DuplicateDetectionService deduplicationService,
            CategorizationService categorizationService,
            TransferDetectionService transferDetectionService) {
        this.glmOcrAdapter = glmOcrAdapter;
        this.ollamaAdapter = ollamaAdapter;
        this.aiConfig = aiConfig;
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
        Files.copy(file.getInputStream(), filePath, java.nio.file.StandardCopyOption.REPLACE_EXISTING);

        // Resolve effective MIME type
        String mimeType = resolveMimeType(file, filePath);

        // Create upload record
        Upload upload = new Upload();
        upload.setAccountId(accountId);
        upload.setFilename(storedName);
        upload.setOriginalName(file.getOriginalFilename());
        upload.setMimeType(mimeType);
        upload.setStatus(Upload.UploadStatus.PROCESSING);
        upload = uploadRepository.save(upload);

        try {
            /*
             * Prepare page images for GLM-OCR.
             *
             * PDFs are split into individual PNG pages because the GLM-OCR sidecar's
             * PageLoader only supports image data URIs (image/png, image/jpeg, etc.).
             * Sending a raw PDF data URI causes "Error loading image" on the sidecar.
             *
             * JPEG/PNG uploads are sent as-is in a single-element list, preserving the
             * original quality and avoiding an unnecessary re-encode step.
             *
             * GLM-OCR treats a list of images as pages of one logical document, so
             * multi-page PDFs are handled as a single coherent OCR run.
             */
            PageBundle bundle = toPageBundle(filePath, mimeType);
            log.info("Processing upload: {} ({}, {} page(s))", storedName, mimeType, bundle.pages().size());

            List<AiParsedTransaction> parsed;

            boolean qwen3Enabled = aiConfig.getQwen3Extraction().isEnabled();
            if (qwen3Enabled) {
                // Mode A: GLM-OCR extracts Markdown → Qwen3 parses transactions
                String ocrMarkdown = glmOcrAdapter.extractText(bundle.pages(), bundle.imageMimeType());
                log.info("GLM-OCR extracted {} chars of Markdown", ocrMarkdown.length());
                parsed = ollamaAdapter.parseTransactions(ocrMarkdown, null);
            } else {
                // Mode B: GLM-OCR extracts and structures transactions in one pass
                log.info("GLM-OCR single-step extraction starting");
                parsed = glmOcrAdapter.extractTransactions(bundle.pages(), bundle.imageMimeType());
                log.info("GLM-OCR single-step extracted {} transactions", parsed.size());
            }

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

    /**
     * Holds a list of page image byte arrays and the MIME type that describes them.
     *
     * @param pages         one byte[] per rendered page
     * @param imageMimeType MIME type of every entry in {@code pages}
     */
    private record PageBundle(List<byte[]> pages, String imageMimeType) {
    }

    /**
     * Converts an uploaded file into a {@link PageBundle} ready for GLM-OCR.
     * <ul>
     *   <li>PDF → each page rendered to PNG at {@value #PDF_RENDER_DPI} DPI</li>
     *   <li>JPEG / PNG / other image → raw bytes wrapped in a single-element list</li>
     * </ul>
     */
    private PageBundle toPageBundle(Path filePath, String mimeType) throws IOException {
        if ("application/pdf".equalsIgnoreCase(mimeType)) {
            List<byte[]> pages = new ArrayList<>();
            try (PDDocument doc = Loader.loadPDF(filePath.toFile())) {
                PDFRenderer renderer = new PDFRenderer(doc);
                int pageCount = Math.min(doc.getNumberOfPages(), PDF_MAX_PAGES);
                log.debug("Rendering PDF: {} pages at {} DPI", pageCount, PDF_RENDER_DPI);
                for (int i = 0; i < pageCount; i++) {
                    BufferedImage img = renderer.renderImageWithDPI(i, PDF_RENDER_DPI);
                    ByteArrayOutputStream baos = new ByteArrayOutputStream();
                    ImageIO.write(img, "png", baos);
                    pages.add(baos.toByteArray());
                }
            }
            return new PageBundle(pages, "image/png");
        } else {
            // JPEG, PNG, or other image — send raw bytes; preserve original format
            return new PageBundle(List.of(Files.readAllBytes(filePath)), mimeType);
        }
    }

    /**
     * Resolves the effective MIME type for an uploaded file.
     * Prefers the browser-supplied Content-Type but falls back to extension and OS probe.
     */
    private String resolveMimeType(MultipartFile file, Path filePath) {
        String contentType = file.getContentType();
        if (contentType != null && !contentType.isBlank() && !contentType.equals("application/octet-stream")) {
            return contentType;
        }
        String name = (file.getOriginalFilename() != null ? file.getOriginalFilename() : "").toLowerCase();
        if (name.endsWith(".pdf"))                          return "application/pdf";
        if (name.endsWith(".jpg") || name.endsWith(".jpeg")) return "image/jpeg";
        if (name.endsWith(".png"))                          return "image/png";
        if (name.endsWith(".webp"))                         return "image/webp";
        try {
            String probed = Files.probeContentType(filePath);
            if (probed != null && !probed.isBlank()) return probed;
        } catch (IOException ignored) {
        }
        return "application/octet-stream";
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
            List<AiParsedTransaction> parsed = ollamaAdapter.parseTransactions(text, null);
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

        try {
            tx.setTransactionDate(LocalDate.parse(pt.date()));
        } catch (DateTimeParseException e) {
            tx.setTransactionDate(LocalDate.now());
        }

        tx.setTransactionTime(LocalTime.MIDNIGHT);
        if (pt.time() != null && !pt.time().isBlank()) {
            try {
                tx.setTransactionTime(LocalTime.parse(pt.time()));
            } catch (DateTimeParseException ignored) {
            }
        }

        try {
            tx.setTransactionType(Transaction.TransactionType.valueOf(pt.type().toUpperCase()));
        } catch (Exception e) {
            tx.setTransactionType(Transaction.TransactionType.DEBIT);
        }

        tx.setHashFingerprint(deduplicationService.computeFingerprint(
                tx.getTransactionDate(), tx.getTransactionTime(),
                tx.getDescription(), tx.getAmount(), tx.getTransactionType()));

        return tx;
    }
}
