package com.financialtrap.adapter;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.financialtrap.config.AiConfig;
import com.financialtrap.dto.AiParsedTransaction;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

import java.util.Collections;
import java.util.List;
import java.util.Map;

@Component
public class OllamaAdapter implements AiAdapter {

    private static final Logger log = LoggerFactory.getLogger(OllamaAdapter.class);

    private final WebClient ollamaClient;
    private final AiConfig aiConfig;
    private final ObjectMapper objectMapper;

    public OllamaAdapter(AiConfig aiConfig, ObjectMapper objectMapper) {
        this.aiConfig = aiConfig;
        this.objectMapper = objectMapper;
        this.ollamaClient = WebClient.builder()
                .baseUrl(aiConfig.getOllama().getBaseUrl())
                .build();
    }

    @Override
    public List<AiParsedTransaction> parseTransactions(String text, List<byte[]> images) {
        try {
            String prompt = buildPrompt(text != null ? text : "");

            Map<String, Object> request = new java.util.HashMap<>();
            request.put("model", aiConfig.getOllama().getModel());
            request.put("prompt", prompt);
            request.put("stream", false);
            request.put("format", "json");

            if (images != null && !images.isEmpty()) {
                List<String> b64Images = images.stream()
                        .map(b -> java.util.Base64.getEncoder().encodeToString(b))
                        .toList();
                request.put("images", b64Images);
            }

            String responseBody = ollamaClient.post()
                    .uri("/api/generate")
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue(request)
                    .retrieve()
                    .bodyToMono(String.class)
                    .block();

            log.info("Ollama response received: ", responseBody);

            // Parse the Ollama response — extract the "response" field
            JsonNode root = objectMapper.readTree(responseBody);
            String jsonResponse = root.has("response") ? root.get("response").asText() : responseBody;

            // Parse the JSON array of transactions
            JsonNode parsed = objectMapper.readTree(jsonResponse);
            JsonNode txArray = parsed.has("transactions") ? parsed.get("transactions") : parsed;

            return objectMapper.convertValue(txArray, new TypeReference<List<AiParsedTransaction>>() {
            });
        } catch (Exception e) {
            log.error("Transaction parsing failed", e);
            return Collections.emptyList();
        }
    }

    private String buildPrompt(String text) {
        return """
                You are a financial statement parser. Extract all transactions from the following bank statement text.

                Return a JSON object with a "transactions" array. Each transaction must have:
                - "date": date in YYYY-MM-DD format
                - "time": time in HH:mm:ss format if available, otherwise null
                - "description": the merchant or transaction description
                - "amount": the amount as a positive number
                - "type": either "DEBIT" or "CREDIT"
                - "category": one of: utilities, grocery, food_dining, gas, services, healthcare, transportation, shopping, financial, income, uncategorized
                - "confidence": your confidence level from 0.0 to 1.0
                - "referenceId": any explicit transaction reference id or receipt number found, null if not present

                Bank statement text:
                \"\"\"
                %s
                \"\"\"

                Return ONLY valid JSON, no explanation.
                """
                .formatted(text);
    }
}
