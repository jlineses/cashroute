---
description: Migrate document OCR processing from Ollama/Qwen3-VL to GLM-OCR
---

# GLM-OCR Migration Workflow

## Overview

This workflow migrates CashRoute's document processing pipeline from the current
Ollama-hosted Qwen3-VL vision model to **GLM-OCR** — a specialized, state-of-the-art
OCR model (0.9B params, #1 on OmniDocBench V1.5), also served via **Ollama**.

**Resolved decisions:**
- ✅ **Deployment**: Self-hosted via Ollama (`ollama pull glm-ocr:latest`)
- ✅ **Primary input**: PDFs. PDFBox page rendering stays in `DocumentParserService`;
  each rendered page image is sent to GLM-OCR. GLM-OCR Flask sidecar accepts images,
  not raw PDFs via HTTP — PDFBox bridges this.
- ✅ **Qwen3 toggle default**: `QWEN3_EXTRACTION_ENABLED=true` — two-step pipeline is
  the default. Set to `false` only after Mode B quality has been validated.

**Critical Ollama note from official GLM-OCR docs:**
> Due to limitations in Ollama's OpenAI-compatible API for vision requests, you **must**
> use Ollama's native `/api/generate` endpoint (not `/api/chat`) with `api_mode: ollama_generate`.

---

## Architecture Modes

### Mode A — Two-Step (Qwen3 ON, default)

```
[PDF Upload]
    → [DocumentParserService: PDFBox renders PDF pages → List<byte[]> images]
    → [GLM-OCR Flask Sidecar :5002]
         → POST /glmocr/parse (base64 page images)
         → Ollama :11434 /api/generate (glm-ocr:latest model)
         → returns clean Markdown text
    → [OllamaAdapter → qwen3-vl:4b]
         → POST /api/chat with Markdown + extraction prompt
         → returns JSON transactions
```

### Mode B — Single-Step (Qwen3 OFF)

```
[PDF Upload]
    → [DocumentParserService: PDFBox renders PDF pages → List<byte[]> images]
    → [GLM-OCR Flask Sidecar :5002]
         → POST /glmocr/parse (base64 page images + extraction prompt)
         → Ollama :11434 /api/generate (glm-ocr:latest model)
         → returns JSON transactions directly
```

Toggle: `QWEN3_EXTRACTION_ENABLED=true|false` env var.

---

## Key Files Involved (Current)

- `server/src/main/java/com/financialtrap/adapter/AiAdapter.java`
- `server/src/main/java/com/financialtrap/adapter/OllamaAdapter.java`
- `server/src/main/java/com/financialtrap/service/DocumentParserService.java`
- `server/src/main/java/com/financialtrap/config/AiConfig.java`
- `server/src/main/resources/application.yml`
- `docker-compose.yml`

---

## Migration Steps

### Step 1: Pull GLM-OCR Model into Ollama

On the host machine (or via Ollama container entrypoint):

```bash
ollama pull glm-ocr:latest
```

In `docker-compose.yml`, add a one-shot init container or an entrypoint command
on the `ollama` service to pull the model automatically on first start:

```yaml
ollama:
  image: ollama/ollama:latest
  ports:
    - "11434:11434"
  volumes:
    - ollama_models:/root/.ollama
  entrypoint: ["/bin/sh", "-c", "ollama serve & sleep 5 && ollama pull glm-ocr:latest && wait"]
  runtime: nvidia
  environment:
    - NVIDIA_VISIBLE_DEVICES=all
  deploy:
    resources:
      reservations:
        devices:
          - driver: nvidia
            count: 1
            capabilities: [gpu]
```

> The existing Ollama service now hosts **two models**: `glm-ocr:latest` (for OCR)
> and `qwen3-vl:4b` (for transaction extraction when Qwen3 is enabled).

---

### Step 2: Add GLM-OCR Flask Sidecar to Docker Compose

The sidecar bridges the Java backend (HTTP) to GLM-OCR running in Ollama.
It also handles layout detection (PP-DocLayout-V3) and image tiling.

```yaml
glm-ocr:
  image: python:3.12-slim
  working_dir: /app
  command: >
    bash -c "pip install 'glmocr[selfhosted,server]' && python -m glmocr.server"
  ports:
    - "5002:5002"
  volumes:
    - ./docker/glmocr-config.yaml:/app/config.yaml
  depends_on:
    - ollama
```

> Use `glmocr[selfhosted,server]` — `selfhosted` includes the PP-DocLayout-V3
> layout detection model required for multi-region OCR. `server` adds Flask.

---

### Step 3: Create `docker/glmocr-config.yaml`

```yaml
server:
  host: "0.0.0.0"
  port: 5002

pipeline:
  maas:
    enabled: false   # Self-hosted mode

  ocr_api:
    api_host: ollama         # Docker service name
    api_port: 11434
    api_path: /api/generate  # Must use native Ollama endpoint (NOT /api/chat)
    model: glm-ocr:latest
    api_mode: ollama_generate  # Required for Ollama vision compatibility

result_formatter:
  # "markdown" when Qwen3 is ON (Mode A)
  # "json" or "both" when Qwen3 is OFF (Mode B)
  output_format: markdown
```

> ⚠️ `api_path: /api/generate` and `api_mode: ollama_generate` are **mandatory**
> for Ollama. Using `/api/chat` causes 502 Bad Gateway errors with GLM-OCR vision requests.

---

### Step 4: Add Config Classes to `AiConfig.java`

Extend `AiConfig.java` with two new inner classes and bind from `application.yml`:

```java
// GLM-OCR sidecar connection settings
public static class GlmOcrConfig {
    private String baseUrl = "http://localhost:5002";

    public String getBaseUrl() { return baseUrl; }
    public void setBaseUrl(String baseUrl) { this.baseUrl = baseUrl; }
}

// Toggle for the Qwen3 extraction step
public static class Qwen3ExtractionConfig {
    private boolean enabled = true; // Default: two-step mode

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
}
```

Add both to `AiConfig`:
```java
private GlmOcrConfig glmOcr = new GlmOcrConfig();
private Qwen3ExtractionConfig qwen3Extraction = new Qwen3ExtractionConfig();
// ... add getters/setters
```

Update `application.yml`:
```yaml
cashroute:
  ai:
    provider: glm-ocr
    glm-ocr:
      base-url: ${GLMOCR_BASE_URL:http://localhost:5002}
    qwen3-extraction:
      enabled: ${QWEN3_EXTRACTION_ENABLED:true}   # ← THE TOGGLE
    ollama:
      base-url: ${OLLAMA_BASE_URL:http://localhost:11434}
      model: ${OLLAMA_MODEL:qwen3-vl:4b}          # Only used when toggle is ON
```

---

### Step 5: Create `OcrAdapter.java` Interface

Create `server/src/main/java/com/financialtrap/adapter/OcrAdapter.java`:

```java
package com.financialtrap.adapter;

import com.financialtrap.dto.AiParsedTransaction;
import java.util.List;

public interface OcrAdapter {
    /** Extracts readable text (Markdown) from document page images. Used in Mode A. */
    String extractText(List<byte[]> pageImages);

    /** Extracts transactions directly from document page images. Used in Mode B. */
    List<AiParsedTransaction> extractTransactions(List<byte[]> pageImages);
}
```

---

### Step 6: Create `GlmOcrAdapter.java`

Create `server/src/main/java/com/financialtrap/adapter/GlmOcrAdapter.java`.

This adapter:
1. Base64-encodes the page images as `data:image/png;base64,...` data URIs.
2. POSTs to `POST /glmocr/parse` on the Flask sidecar.
3. Returns either Markdown text (Mode A) or parsed transactions (Mode B).

```java
@Component
public class GlmOcrAdapter implements OcrAdapter {

    private final WebClient glmOcrClient;
    private final ObjectMapper objectMapper;

    public GlmOcrAdapter(AiConfig aiConfig, ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
        this.glmOcrClient = WebClient.builder()
                .baseUrl(aiConfig.getGlmOcr().getBaseUrl())
                .build();
    }

    @Override
    public String extractText(List<byte[]> pageImages) {
        List<String> dataUris = toDataUris(pageImages);
        Map<String, Object> request = Map.of("images", dataUris);

        String response = glmOcrClient.post()
                .uri("/glmocr/parse")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(request)
                .retrieve()
                .bodyToMono(String.class)
                .block();

        // Parse and return "result" field (Markdown text)
        JsonNode root = objectMapper.readTree(response);
        return root.path("result").asText();
    }

    @Override
    public List<AiParsedTransaction> extractTransactions(List<byte[]> pageImages) {
        // Mode B: glmocr-config.yaml has output_format: json
        // GLM-OCR returns structured JSON; parse it into AiParsedTransaction list
        String response = extractText(pageImages); // sidecar returns JSON string
        JsonNode parsed = objectMapper.readTree(response);
        JsonNode txArray = parsed.has("transactions") ? parsed.get("transactions") : parsed;
        return objectMapper.convertValue(txArray, new TypeReference<List<AiParsedTransaction>>() {});
    }

    private List<String> toDataUris(List<byte[]> images) {
        return images.stream()
                .map(b -> "data:image/png;base64," + Base64.getEncoder().encodeToString(b))
                .toList();
    }
}
```

---

### Step 7: Refactor `DocumentParserService.java`

**What changes:**
- PDFBox page rendering is **kept** (PDFs → images for GLM-OCR sidecar).
- The rendered images are passed to `GlmOcrAdapter`, not `OllamaAdapter`.
- Branching logic on `aiConfig.getQwen3Extraction().isEnabled()`.

```java
public UploadResponseDTO processUpload(Long accountId, MultipartFile file) throws IOException {
    // ... file save logic unchanged ...

    // ── Render document to images (PDFBox for PDF, raw bytes for image) ──
    List<byte[]> pages = renderToPageImages(file);

    // ── Choose pipeline based on toggle ──
    List<AiParsedTransaction> parsed;

    if (aiConfig.getQwen3Extraction().isEnabled()) {
        // Mode A: GLM-OCR reads → Qwen3 extracts
        String ocrMarkdown = glmOcrAdapter.extractText(pages);
        log.info("GLM-OCR extracted {} chars of Markdown", ocrMarkdown.length());
        parsed = ollamaAdapter.parseTransactions(ocrMarkdown, null);
    } else {
        // Mode B: GLM-OCR reads and extracts in one step
        parsed = glmOcrAdapter.extractTransactions(pages);
        log.info("GLM-OCR single-step extracted {} transactions", parsed.size());
    }

    // ... dedup, categorize, save — unchanged ...
}

private List<byte[]> renderToPageImages(MultipartFile file) throws IOException {
    String mimeType = file.getContentType();
    if ("application/pdf".equals(mimeType)) {
        List<byte[]> pages = new ArrayList<>();
        Path saved = /* saved file path */;
        try (PDDocument doc = Loader.loadPDF(saved.toFile())) {
            PDFRenderer renderer = new PDFRenderer(doc);
            int pageCount = Math.min(doc.getNumberOfPages(), 10); // up to 10 pages
            for (int i = 0; i < pageCount; i++) {
                BufferedImage img = renderer.renderImageWithDPI(i, 150);
                ByteArrayOutputStream baos = new ByteArrayOutputStream();
                ImageIO.write(img, "png", baos);
                pages.add(baos.toByteArray());
            }
        }
        return pages;
    } else {
        // Image file — send as-is
        return List.of(file.getBytes());
    }
}
```

> PDFBox stays in `pom.xml` — it remains responsible for PDF→image conversion
> since GLM-OCR Flask sidecar accepts images via HTTP, not raw PDF bytes.

---

### Step 8: Update `OllamaAdapter` Prompt (Mode A only)

Update `OllamaAdapter.buildPrompt()` to accept clean OCR Markdown:

```java
private String buildPrompt(String ocrMarkdown) {
    return """
        You are a financial statement parser. The following is OCR-extracted Markdown
        from a bank statement. Extract all transactions.

        Return a JSON object with a "transactions" array. Each transaction must have:
        - "date": date in YYYY-MM-DD format
        - "time": time in HH:mm:ss format if available, otherwise null
        - "description": the merchant or transaction description
        - "amount": the amount as a positive number
        - "type": either "DEBIT" or "CREDIT"
        - "category": one of: utilities, grocery, food_dining, gas, services,
                      healthcare, transportation, shopping, financial, income, uncategorized
        - "confidence": your confidence level from 0.0 to 1.0
        - "referenceId": any explicit transaction reference id, null if not present

        OCR Document:
        %s

        Return ONLY valid JSON, no explanation.
        """.formatted(ocrMarkdown);
}
```

The `images` parameter in `OllamaAdapter.parseTransactions()` can be ignored/removed
since images are now fully handled by GLM-OCR upstream.

---

### Step 9: Update `docker-compose.yml` Environment

Full updated `server` environment block:

```yaml
server:
  environment:
    - DB_HOST=postgres
    - DB_PORT=5432
    - DB_NAME=cashroute
    - DB_USERNAME=cashroute
    - DB_PASSWORD=${DB_PASSWORD:-changeme}
    - GLMOCR_BASE_URL=http://glm-ocr:5002        # GLM-OCR Flask sidecar
    - QWEN3_EXTRACTION_ENABLED=true               # Set false to disable Qwen3 step
    - OLLAMA_BASE_URL=http://ollama:11434         # Shared Ollama (glm-ocr + qwen3)
    - OLLAMA_MODEL=qwen3-vl:4b                   # Only used when QWEN3_EXTRACTION_ENABLED=true
    - UPLOAD_PATH=/app/data/uploads
```

**Switching modes:**
```bash
# Two-step (high accuracy) — default
QWEN3_EXTRACTION_ENABLED=true docker compose up

# Single-step (fast, lower resource)
QWEN3_EXTRACTION_ENABLED=false docker compose up
```

---

### Step 10: Testing

**Before testing**, pull both models in Ollama:
```bash
ollama pull glm-ocr:latest
ollama pull qwen3-vl:4b
```

**Test Mode A (Qwen3 ON):**
1. `QWEN3_EXTRACTION_ENABLED=true docker compose up`
2. Upload a PDF bank statement via the UI.
3. Confirm GLM-OCR sidecar logs show Markdown returned.
4. Confirm Java backend logs show `"GLM-OCR extracted N chars of Markdown"`.
5. Confirm Ollama logs show a `qwen3-vl:4b` request.
6. Verify transactions appear in the database with correct amounts, dates, categories.

**Test Mode B (Qwen3 OFF):**
1. `QWEN3_EXTRACTION_ENABLED=false docker compose up`
2. Upload the same PDF.
3. Confirm **no** `qwen3-vl:4b` Ollama request in logs.
4. Confirm Java backend logs show `"GLM-OCR single-step extracted N transactions"`.
5. Compare result quality vs. Mode A.

**Edge cases:**
- Multi-page PDF (5+ pages) — confirm all pages are rendered and sent.
- Image upload (JPG/PNG) — confirm PDFBox is skipped, raw bytes sent directly.
- Oversized PDF (>50MB) — confirm Spring multipart limit applies.

---

## Files to Create / Modify

| Action   | File                                                                                    |
|----------|-----------------------------------------------------------------------------------------|
| MODIFY   | `docker-compose.yml` — add `glm-ocr` sidecar, update Ollama entrypoint, add env vars   |
| CREATE   | `docker/glmocr-config.yaml` — Ollama-mode sidecar config                               |
| MODIFY   | `server/src/main/resources/application.yml` — add `glm-ocr` and `qwen3-extraction` props |
| MODIFY   | `server/src/main/java/com/financialtrap/config/AiConfig.java` — two new inner classes  |
| CREATE   | `server/src/main/java/com/financialtrap/adapter/OcrAdapter.java` — new interface       |
| CREATE   | `server/src/main/java/com/financialtrap/adapter/GlmOcrAdapter.java` — new adapter      |
| MODIFY   | `server/src/main/java/com/financialtrap/service/DocumentParserService.java` — branching logic |
| MODIFY   | `server/src/main/java/com/financialtrap/adapter/OllamaAdapter.java` — updated prompt   |
| KEEP     | `server/pom.xml` — PDFBox stays (needed for PDF → image rendering)                     |

---


## All Decisions Resolved — Ready to Execute

| Decision | Resolution |
|----------|------------|
| GLM-OCR deployment mode | Self-hosted Ollama (`glm-ocr:latest`) |
| PDF handling | PDFBox renders PDF pages → images → GLM-OCR sidecar |
| Qwen3 toggle default | `QWEN3_EXTRACTION_ENABLED=true` (two-step, high accuracy) |

