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

            Map<String, Object> message = new java.util.HashMap<>();
            message.put("role", "user");
            message.put("content", prompt);

            // Images are now handled by GLM-OCR upstream. If images are still
            // passed (legacy path), forward them to Qwen3 for backward compatibility.
            if (images != null && !images.isEmpty()) {
                List<String> b64Images = images.stream()
                        .map(b -> java.util.Base64.getEncoder().encodeToString(b))
                        .toList();
                message.put("images", b64Images);
            }

            Map<String, Object> request = new java.util.HashMap<>();
            request.put("model", aiConfig.getOllama().getModel());
            request.put("messages", java.util.List.of(message));
            request.put("stream", false);
            request.put("format", "json");

            String responseBody = ollamaClient.post()
                    .uri("/api/chat")
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue(request)
                    .retrieve()
                    .onStatus(status -> status.is4xxClientError() || status.is5xxServerError(),
                            clientResponse -> clientResponse.bodyToMono(String.class)
                                    .flatMap(errorBody -> {
                                        log.error("Ollama API error: {} - {}", clientResponse.statusCode(), errorBody);
                                        return Mono.error(new RuntimeException(
                                                "Ollama API error: " + clientResponse.statusCode() + " " + errorBody));
                                    }))
                    .bodyToMono(String.class)
                    .block();

            // Parse the Ollama response — handle both /api/generate ("response") and
            // /api/chat ("message.content")
            JsonNode root = objectMapper.readTree(responseBody);
            String jsonResponse;
            if (root.has("message")) {
                jsonResponse = root.get("message").get("content").asText();
            } else if (root.has("response")) {
                jsonResponse = root.get("response").asText();
            } else {
                jsonResponse = responseBody;
            }

            // Parse the JSON array of transactions
            JsonNode parsed = objectMapper.readTree(jsonResponse);
            JsonNode txArray = parsed.has("transactions") ? parsed.get("transactions") : parsed;
            log.info("Ollama response received: {}", txArray);

            return objectMapper.convertValue(txArray, new TypeReference<List<AiParsedTransaction>>() {
            });
        } catch (Exception e) {
            log.error("Transaction parsing failed", e);
            return Collections.emptyList();
        }
    }

    private String buildPrompt(String ocrText) {
        return """
                You are a financial statement parser. The following is OCR-extracted text
                from a bank statement. Extract all transactions.

                Return a JSON object with a "transactions" array. Each transaction must have:
                - "date": date in YYYY-MM-DD format
                - "time": time in HH:mm:ss format if available, otherwise null
                - "description": the merchant or transaction description
                - "amount": the amount as a positive number
                - "type": either "DEBIT" or "CREDIT"
                - "category": one of: utilities, grocery, food_dining, gas, services, healthcare, transportation, shopping, financial, income, uncategorized
                - "confidence": your confidence level from 0.0 to 1.0
                - "referenceId": any explicit transaction reference id or receipt number found, null if not present

                OCR Document:
                %s

                Return ONLY valid JSON, no explanation.
                """
                .formatted(ocrText);
    }
}
