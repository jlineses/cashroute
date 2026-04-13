package com.cashroute.adapter;

import com.cashroute.config.AiConfig;
import com.cashroute.dto.AiParsedTransaction;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.util.Base64;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * Adapter that communicates with the GLM-OCR Flask sidecar for document OCR.
 * <p>
 * The sidecar runs on port 5002 and internally calls Ollama's /api/generate
 * endpoint with the glm-ocr model. Layout detection (PP-DocLayout-V3) and
 * parallel region OCR are handled entirely by the sidecar pipeline.
 * <p>
 * Each page image is wrapped as a {@code data:<imageMimeType>;base64,...} URI
 * before being sent. The SDK's {@code ocr_client.py} requires this prefix to
 * correctly strip the base64 payload; without it the SDK treats the string as
 * a file-system path and the request fails silently.
 * <p>
 * A list of images is treated by the GLM-OCR pipeline as pages of a single
 * logical document, so multi-page PDFs are handled correctly when the caller
 * provides one entry per rendered page.
 */
@Component
@SuppressWarnings("null")
public class GlmOcrAdapter implements OcrAdapter {

    private static final Logger log = LoggerFactory.getLogger(GlmOcrAdapter.class);

    private final WebClient glmOcrClient;
    private final ObjectMapper objectMapper;

    public GlmOcrAdapter(AiConfig aiConfig, ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
        this.glmOcrClient = WebClient.builder()
                .baseUrl(aiConfig.getGlmOcr().getBaseUrl())
                .codecs(configurer -> configurer
                        .defaultCodecs()
                        .maxInMemorySize(50 * 1024 * 1024)) // 50 MB for large OCR responses
                .build();
    }

    @Override
    public String extractText(List<byte[]> pageImages, String imageMimeType) {
        try {
            log.debug("GLM-OCR extractText starting ({} pages, {})", pageImages.size(), imageMimeType);
            List<String> dataUris = toDataUris(pageImages, imageMimeType);
            String responseBody = post(dataUris);

            JsonNode root = objectMapper.readTree(responseBody);

            if (root.has("markdown_result") && !root.get("markdown_result").asText().isBlank()) {
                return root.get("markdown_result").asText();
            } else if (root.has("md_results") && !root.get("md_results").asText().isBlank()) {
                return root.get("md_results").asText();
            } else if (root.has("json_result")) {
                JsonNode json = root.get("json_result");
                return json.isTextual() ? json.asText() : json.toString();
            }
            return responseBody;
        } catch (Exception e) {
            log.error("GLM-OCR text extraction failed", e);
            throw new RuntimeException("GLM-OCR text extraction failed: " + e.getMessage(), e);
        }
    }

    @Override
    public List<AiParsedTransaction> extractTransactions(List<byte[]> pageImages, String imageMimeType) {
        try {
            log.info("GLM-OCR extractTransactions starting ({} pages, {})", pageImages.size(), imageMimeType);
            List<String> dataUris = toDataUris(pageImages, imageMimeType);
            String responseBody = post(dataUris);

            JsonNode root = objectMapper.readTree(responseBody);
            JsonNode txArray = null;

            if (root.has("json_result")) {
                txArray = root.get("json_result");
            } else if (root.has("markdown_result")) {
                String markdown = root.get("markdown_result").asText();
                try {
                    txArray = objectMapper.readTree(markdown);
                } catch (Exception e) {
                    log.warn("Sidecar returned markdown when JSON was expected. Content: {}", markdown);
                }
            }

            if (txArray == null || (!txArray.isArray() && !txArray.has("transactions"))) {
                log.warn("GLM-OCR: No structured transactions found in response.");
                return Collections.emptyList();
            }

            if (txArray.has("transactions")) {
                txArray = txArray.get("transactions");
            }

            log.info("GLM-OCR extracted {} transactions", txArray.size());
            return objectMapper.convertValue(txArray, new TypeReference<List<AiParsedTransaction>>() {
            });
        } catch (Exception e) {
            log.error("GLM-OCR transaction extraction failed", e);
            return Collections.emptyList();
        }
    }

    // ── private helpers ──────────────────────────────────────────────────────

    /**
     * POSTs a list of image data URIs to the sidecar and returns the raw response body.
     */
    private String post(List<String> dataUris) {
        Map<String, Object> request = Map.of("images", dataUris);

        String responseBody = glmOcrClient.post()
                .uri("/glmocr/parse")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(request)
                .retrieve()
                .onStatus(
                        status -> status.is4xxClientError() || status.is5xxServerError(),
                        clientResponse -> clientResponse.bodyToMono(String.class)
                                .flatMap(errorBody -> {
                                    log.error("GLM-OCR API error: {} - {}", clientResponse.statusCode(), errorBody);
                                    return Mono.error(new RuntimeException(
                                            "GLM-OCR API error: " + clientResponse.statusCode() + " " + errorBody));
                                }))
                .bodyToMono(String.class)
                .block();

        if (responseBody == null) {
            throw new RuntimeException("GLM-OCR returned empty response");
        }
        log.debug("GLM-OCR response received ({} chars)", responseBody.length());
        return responseBody;
    }

    /**
     * Converts a list of raw image byte arrays to properly-prefixed data URIs:
     * {@code data:<imageMimeType>;base64,<data>}.
     * <p>
     * The GLM-OCR SDK's {@code ocr_client.py} strips the prefix and sends only the
     * raw base64 to the model. Without this prefix, the SDK treats the value as a
     * file-system path and the request silently fails.
     */
    private List<String> toDataUris(List<byte[]> images, String imageMimeType) {
        String mime = (imageMimeType != null && !imageMimeType.isBlank()) ? imageMimeType : "image/png";
        return images.stream()
                .map(b -> "data:" + mime + ";base64," + Base64.getEncoder().encodeToString(b))
                .toList();
    }
}
