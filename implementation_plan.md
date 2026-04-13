# Implementation Plan: GLM-OCR Migration for CashRoute

## 1. Executive Summary
This document outlines the architectural shift from a generic vision-language model (Qwen3-VL) to a specialized OCR-first pipeline using **GLM-OCR**. The goal is to improve transaction extraction accuracy by leveraging GLM-OCR's superior document parsing capabilities, while maintaining flexibility through a toggleable two-stage pipeline.

## 2. Architecture Overview

### 2.1 Mode A: Two-Step Pipeline (High Accuracy - Default)
In this mode, GLM-OCR acts as a specialized OCR engine that converts document images into high-fidelity Markdown. This Markdown is then fed into Qwen3-VL for structured transaction extraction.

```mermaid
graph TD
    User[PDF Upload] --> PB[PDFBox: Page Rendering]
    PB --> GO[GLM-OCR Sidecar: Page Parsing]
    GO --> OM[Ollama: glm-ocr:latest]
    OM --> GO
    GO --> JA[Java Backend: Markdown Buffer]
    JA --> QA[OllamaAdapter: Extraction Prompt]
    QA --> OQ[Ollama: qwen3-vl:4b]
    OQ --> QA
    QA --> DB[(PostgreSQL: Transactions)]
```

### 2.2 Mode B: Single-Step Pipeline (High Performance)
In this mode, GLM-OCR handles both OCR and extraction in a single pass. This is faster and requires fewer resources but may have lower extraction quality for complex layouts.

```mermaid
graph TD
    User[PDF Upload] --> PB[PDFBox: Page Rendering]
    PB --> GO[GLM-OCR Sidecar: Direct Extraction]
    GO --> OM[Ollama: glm-ocr:latest]
    OM --> GO
    GO --> DB[(PostgreSQL: Transactions)]
```

## 3. Technology Stack Updates

| Component | Technology | Role |
| :--- | :--- | :--- |
| **OCR Engine** | GLM-OCR (0.9B) | Primary document parser |
| **Sidecar API** | Flask (Python 3.12) | Bridge between Java and Ollama; handles layout detection |
| **Orchestration** | Docker Compose | Service lifecycle and environment management |
| **Backend** | Spring Boot / Java 21 | Business logic, PDF rendering (PDFBox), and routing |
| **Inference Server**| Ollama | Hosts both GLM-OCR and Qwen3-VL models |

## 4. Implementation Roadmap

### Phase 1: Infrastructure & Sidecar Deployment
1.  **Ollama Model Preparation**: Update `docker-compose.yml` to pull `glm-ocr:latest` on startup.
2.  **Sidecar Configuration**: Create `docker/glmocr-config.yaml` to configure Ollama connection settings and output formats.
3.  **Sidecar Service**: Add the `glm-ocr` Flask container to `docker-compose.yml`.

### Phase 2: Java Backend Refactoring
1.  **Configuration Extension**: Update `AiConfig.java` to include toggles for `QWEN3_EXTRACTION_ENABLED` and connection strings for the sidecar.
2.  **Adapter Pattern**:
    - Introduce `OcrAdapter` interface.
    - Implement `GlmOcrAdapter` to communicate with the Flask sidecar via `WebClient`.
3.  **Service Layer Injection**: Update `DocumentParserService` to use the new adapters and implement the branching logic for Mode A vs Mode B.

### Phase 3: Prompt & Extraction Tuning
1.  **Markdown Extraction**: Tune the Markdown output of GLM-OCR to ensure table structures are preserved.
2.  **Refined Prompts**: Update `OllamaAdapter.java` prompts to consume Markdown instead of raw images when Mode A is active.

### Phase 4: Validation & Cleanup
1.  **Integration Testing**: Verify multi-page PDF rendering and extraction.
2.  **Performance Benchmarking**: Compare latency and accuracy between Mode A and Mode B.
3.  **Cleanup**: Deprecate transitionary code and verify Docker resource constraints (NVIDIA/GPU support).

## 5. Security & Risk Assessment

| Risk | Impact | Mitigation Strategy |
| :--- | :--- | :--- |
| **Resource Constraints** | High | Using `0.9B` GLM-OCR reduces GPU memory overhead. Implement model offloading if necessary. |
| **Network Latency** | Medium | Sidecar communications are local to the Docker network. Use `data:image` URIs efficiently. |
| **OCR Hallucination** | Low | Mode A uses two models to cross-verify. Implement confidence score checks in the parser. |

## 6. Testing Strategy
- **Unit Tests**: Test `GlmOcrAdapter` with mocked Flask responses.
- **Integration Tests**: End-to-end upload of a standard PDF bank statement.
- **Manual QA**: Toggle `QWEN3_EXTRACTION_ENABLED` and compare JSON output consistency.

---
> [!IMPORTANT]
> The GLM-OCR sidecar **must** use the native `/api/generate` endpoint of Ollama. Standard OpenAI-compatible vision requests via `/api/chat` are currently incompatible with GLM-OCR's tiling logic.
