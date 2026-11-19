package com.euni.backend.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Slf4j
@Service
@RequiredArgsConstructor
public class GeminiEmbeddingService {

    @Value("${gemini.api-key:}")
    private String systemGeminiApiKey;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(15))
            .build();

    private static final List<String> EMBEDDING_MODELS = List.of(
            "gemini-embedding-001",
            "text-embedding-004"
    );

    private static final Pattern RETRY_AFTER_PATTERN =
            Pattern.compile("retry in ([\\d\\.]+)s", Pattern.CASE_INSENSITIVE);

    /**
     * Compute 768-dimensional embedding vector for given text.
     * Returns a string representation formatted as "[0.01, -0.02, ...]" for PostgreSQL pgvector.
     */
    public String getEmbeddingVectorString(String text, String apiKeyOverride) {
        List<Double> vector = getEmbeddingVector(text, apiKeyOverride);
        if (vector == null || vector.isEmpty()) {
            return null;
        }
        return formatAsPgVector(vector);
    }

    public List<Double> getEmbeddingVector(String text, String apiKeyOverride) {
        String apiKey = (apiKeyOverride != null && !apiKeyOverride.isBlank()) ? apiKeyOverride : systemGeminiApiKey;
        if (apiKey == null || apiKey.isBlank()) {
            log.warn("[EMBEDDING] Không tìm thấy API key.");
            return null;
        }

        int modelIndex = 0;
        while (modelIndex < EMBEDDING_MODELS.size()) {
            String modelName = EMBEDDING_MODELS.get(modelIndex);
            try {
                String endpointUrl = "https://generativelanguage.googleapis.com/v1beta/models/" + modelName + ":embedContent?key=" + apiKey;
                String clean = (text != null && text.length() > 2000) ? text.substring(0, 2000) : (text != null ? text : "");
                Map<String, Object> bodyMap = Map.of(
                        "model", "models/" + modelName,
                        "content", Map.of(
                                "parts", List.of(Map.of("text", clean))
                        ),
                        "outputDimensionality", 768
                );

                String requestBody = objectMapper.writeValueAsString(bodyMap);
                HttpRequest request = HttpRequest.newBuilder()
                        .uri(URI.create(endpointUrl))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(requestBody, StandardCharsets.UTF_8))
                        .timeout(Duration.ofSeconds(30))
                        .build();

                HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
                if (response.statusCode() == 200) {
                    JsonNode root = objectMapper.readTree(response.body());
                    JsonNode valuesNode = root.path("embedding").path("values");
                    if (valuesNode.isArray()) {
                        List<Double> values = new ArrayList<>();
                        for (JsonNode val : valuesNode) {
                            values.add(val.asDouble());
                        }
                        return values;
                    }
                } else if (response.statusCode() == 429) {
                    long waitMs = extractWaitMs(response.body());
                    log.warn("[EMBEDDING] 429 Too Many Requests (Rate limit). Tạm dừng {} giây đợi hết cooldown trước khi gọi tiếp...", waitMs / 1000);
                    Thread.sleep(waitMs);
                    log.info("[EMBEDDING] Hết thời gian chờ, tiếp tục gửi lại request với model '{}'...", modelName);
                    continue; // Gọi lại chính model này
                } else if (response.statusCode() == 404) {
                    log.warn("[EMBEDDING] Model '{}' trả về 404 Not Found, chuyển sang model fallback.", modelName);
                    modelIndex++;
                } else {
                    log.warn("[EMBEDDING] Gemini API trả mã lỗi {}: {}", response.statusCode(), response.body());
                    return null;
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                log.error("[EMBEDDING] Luồng bị ngắt khi sleep chờ 429: {}", e.getMessage());
                return null;
            } catch (Exception e) {
                log.error("[EMBEDDING] Lỗi khi gọi Gemini Embedding API ({}): {}", modelName, e.getMessage());
                try { Thread.sleep(3000); } catch (InterruptedException ignored) {}
            }
        }

        return null;
    }

    /**
     * Call Google Gemini batchEmbedContents API for a batch of texts.
     * When 429 occurs, it sleeps until the cooldown period expires and retries the same model.
     */
    public List<List<Double>> getBatchEmbeddingVectors(List<String> texts, String apiKeyOverride) {
        String apiKey = (apiKeyOverride != null && !apiKeyOverride.isBlank()) ? apiKeyOverride : systemGeminiApiKey;
        if (apiKey == null || apiKey.isBlank()) {
            log.warn("[EMBEDDING] Không tìm thấy API key cho Batch Embedding.");
            return Collections.emptyList();
        }
        if (texts == null || texts.isEmpty()) {
            return Collections.emptyList();
        }

        int modelIndex = 0;
        while (modelIndex < EMBEDDING_MODELS.size()) {
            String modelName = EMBEDDING_MODELS.get(modelIndex);
            try {
                String endpointUrl = "https://generativelanguage.googleapis.com/v1beta/models/" + modelName + ":batchEmbedContents?key=" + apiKey;
                List<Map<String, Object>> requestsList = new ArrayList<>();
                for (String t : texts) {
                    String clean = (t != null && t.length() > 2000) ? t.substring(0, 2000) : (t != null ? t : "");
                    requestsList.add(Map.of(
                            "model", "models/" + modelName,
                            "content", Map.of("parts", List.of(Map.of("text", clean))),
                            "outputDimensionality", 768
                    ));
                }

                Map<String, Object> bodyMap = Map.of("requests", requestsList);
                String requestBody = objectMapper.writeValueAsString(bodyMap);
                HttpRequest request = HttpRequest.newBuilder()
                        .uri(URI.create(endpointUrl))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(requestBody, StandardCharsets.UTF_8))
                        .timeout(Duration.ofSeconds(60))
                        .build();

                HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
                if (response.statusCode() == 200) {
                    JsonNode root = objectMapper.readTree(response.body());
                    JsonNode embeddingsNode = root.path("embeddings");
                    if (embeddingsNode.isArray()) {
                        List<List<Double>> result = new ArrayList<>();
                        for (JsonNode embNode : embeddingsNode) {
                            JsonNode valuesNode = embNode.path("values");
                            List<Double> vector = new ArrayList<>();
                            if (valuesNode.isArray()) {
                                for (JsonNode v : valuesNode) {
                                    vector.add(v.asDouble());
                                }
                            }
                            result.add(vector);
                        }
                        return result;
                    }
                } else if (response.statusCode() == 429) {
                    long waitMs = extractWaitMs(response.body());
                    log.warn("[EMBEDDING] 429 Too Many Requests (Rate limit). Tạm dừng {} giây đợi hết cooldown trước khi gọi tiếp...", waitMs / 1000);
                    Thread.sleep(waitMs);
                    log.info("[EMBEDDING] Hết thời gian chờ, tiếp tục gửi lại batch với model '{}'...", modelName);
                    continue; // Gọi lại chính model này
                } else if (response.statusCode() == 404) {
                    log.warn("[EMBEDDING] Model '{}' trả về 404 Not Found, chuyển sang model fallback.", modelName);
                    modelIndex++;
                } else {
                    log.warn("[EMBEDDING] Gemini batch API trả mã lỗi {}: {}", response.statusCode(), response.body());
                    return Collections.emptyList();
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                log.error("[EMBEDDING] Luồng bị ngắt khi sleep chờ 429: {}", e.getMessage());
                return Collections.emptyList();
            } catch (Exception e) {
                log.error("[EMBEDDING] Lỗi khi gọi Gemini batchEmbedContents ({}): {}", modelName, e.getMessage());
                try { Thread.sleep(3000); } catch (InterruptedException ignored) {}
            }
        }
        return Collections.emptyList();
    }

    private long extractWaitMs(String responseBody) {
        if (responseBody != null) {
            Matcher matcher = RETRY_AFTER_PATTERN.matcher(responseBody);
            if (matcher.find()) {
                try {
                    double sec = Double.parseDouble(matcher.group(1)) + 2.0;
                    return (long) (sec * 1000);
                } catch (Exception ignored) {}
            }
        }
        return 62000L; // Mặc định chờ 62s cho chu kỳ 1 phút của Free Tier
    }

    public static String formatAsPgVector(List<Double> vector) {
        if (vector == null || vector.isEmpty()) {
            return "[]";
        }
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < vector.size(); i++) {
            if (i > 0) sb.append(",");
            sb.append(vector.get(i));
        }
        sb.append("]");
        return sb.toString();
    }
}
