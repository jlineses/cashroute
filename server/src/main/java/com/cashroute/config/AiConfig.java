package com.cashroute.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConfigurationProperties(prefix = "cashroute.ai")
public class AiConfig {

    private String provider = "glm-ocr";
    private OllamaConfig ollama = new OllamaConfig();
    private GlmOcrConfig glmOcr = new GlmOcrConfig();
    private Qwen3ExtractionConfig qwen3Extraction = new Qwen3ExtractionConfig();

    public String getProvider() {
        return provider;
    }

    public void setProvider(String provider) {
        this.provider = provider;
    }

    public OllamaConfig getOllama() {
        return ollama;
    }

    public void setOllama(OllamaConfig ollama) {
        this.ollama = ollama;
    }

    public GlmOcrConfig getGlmOcr() {
        return glmOcr;
    }

    public void setGlmOcr(GlmOcrConfig glmOcr) {
        this.glmOcr = glmOcr;
    }

    public Qwen3ExtractionConfig getQwen3Extraction() {
        return qwen3Extraction;
    }

    public void setQwen3Extraction(Qwen3ExtractionConfig qwen3Extraction) {
        this.qwen3Extraction = qwen3Extraction;
    }

    public static class OllamaConfig {
        private String baseUrl = "http://localhost:11434";
        private String model = "qwen3-vl:4b";

        public String getBaseUrl() {
            return baseUrl;
        }

        public void setBaseUrl(String baseUrl) {
            this.baseUrl = baseUrl;
        }

        public String getModel() {
            return model;
        }

        public void setModel(String model) {
            this.model = model;
        }
    }

    public static class GlmOcrConfig {
        private String baseUrl = "http://localhost:5002";

        public String getBaseUrl() {
            return baseUrl;
        }

        public void setBaseUrl(String baseUrl) {
            this.baseUrl = baseUrl;
        }
    }

    public static class Qwen3ExtractionConfig {
        private boolean enabled = true;

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }
    }
}
