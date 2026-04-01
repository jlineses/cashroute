package com.financialtrap.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConfigurationProperties(prefix = "financialtrap.ai")
public class AiConfig {

    private String provider = "ollama";
    private OllamaConfig ollama = new OllamaConfig();
    public String getProvider() { return provider; }
    public void setProvider(String provider) { this.provider = provider; }
    public OllamaConfig getOllama() { return ollama; }
    public void setOllama(OllamaConfig ollama) { this.ollama = ollama; }

    public static class OllamaConfig {
        private String baseUrl = "http://localhost:11434";
        private String model = "llama3.1";

        public String getBaseUrl() { return baseUrl; }
        public void setBaseUrl(String baseUrl) { this.baseUrl = baseUrl; }
        public String getModel() { return model; }
        public void setModel(String model) { this.model = model; }
    }
}
