package com.euni.backend.service;

import com.euni.backend.dto.request.AiGenerateRequest;
import com.euni.backend.entity.User;
import com.euni.backend.entity.UserAiCredential;
import com.euni.backend.entity.UserAiModelConfig;
import com.euni.backend.entity.enums.AiProvider;
import com.euni.backend.repository.UserAiCredentialRepository;
import com.euni.backend.repository.UserRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

@Slf4j
@Service
@RequiredArgsConstructor
public class GeminiAiService {

    @Value("${gemini.api-key:}")
    private String systemApiKey;

    @Value("${gemini.model:gemini-2.5-flash}")
    private String systemModel;

    private final AiPromptResolver promptResolver;
    private final OpenAiStreamingClient openAiStreamingClient;
    private final UserRepository userRepository;
    private final UserAiCredentialRepository credentialRepository;
    private final UserAiModelConfigService modelConfigService;
    private final CryptoService cryptoService;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    public record ResolvedConfig(AiProvider provider, String apiKey, String model, String baseUrl,
                                  Double temperature, Integer maxTokens) {}

    public void streamGenerate(AiGenerateRequest request, SseEmitter emitter) {
        streamGenerate(request, emitter, null, null);
    }

    public void streamGenerate(AiGenerateRequest request, SseEmitter emitter, String username) {
        streamGenerate(request, emitter, username, null);
    }

    public void streamGenerate(AiGenerateRequest request, SseEmitter emitter, String username, AtomicBoolean isCancelled) {
        long startTime = System.currentTimeMillis();
        String traceId = UUID.randomUUID().toString().substring(0, 8);
        log.info("[AI-TRACE][{}] Yêu cầu AI | Type: {}, User: {}, ModelOverride: {}, CredIdOverride: {}",
                traceId, request.getContentType(), username, request.getModelName(), request.getCredentialId());

        if (isCancelled != null && isCancelled.get()) {
            log.info("[AI-TRACE][{}] Yêu cầu đã bị hủy trước khi khởi tạo", traceId);
            return;
        }

        ResolvedConfig config = resolveConfig(username, request.getContentType(), request.getCredentialId(), request.getModelName());
        if (config == null || config.apiKey() == null || config.apiKey().isBlank()) {
            log.warn("[AI-TRACE][{}] Không tìm thấy API Key (User hoặc System). Dùng mock fallback.", traceId);
            streamMockResponse(emitter);
            return;
        }

        String promptText = promptResolver.buildFullPrompt(request);

        Double effectiveTemp = request.getTemperature() != null ? request.getTemperature() : config.temperature();
        Integer effectiveTokens = request.getMaxTokens() != null ? request.getMaxTokens() : config.maxTokens();
        ResolvedConfig effectiveConfig = new ResolvedConfig(config.provider(), config.apiKey(), config.model(),
                config.baseUrl(), effectiveTemp, effectiveTokens);

        if (effectiveConfig.provider() == AiProvider.OPENAI || effectiveConfig.provider() == AiProvider.DEEPSEEK || effectiveConfig.provider() == AiProvider.CUSTOM) {
            openAiStreamingClient.streamChatCompletion(effectiveConfig.baseUrl(), effectiveConfig.apiKey(), effectiveConfig.model(),
                    effectiveConfig.temperature(), effectiveConfig.maxTokens(), promptText, emitter, traceId, isCancelled);
            return;
        }

        executeGeminiStreaming(effectiveConfig, promptText, emitter, traceId, startTime, isCancelled);
    }

    /**
     * Dedicated system-level Gemini call for RAG tasks.
     * Always uses system GEMINI_API_KEY and system model, completely ignoring user settings/BYOK.
     */
    public String generateSystemGeminiJson(String systemInstruction, String promptText) {
        return generateSystemGeminiJson(systemInstruction, promptText, null);
    }

    public String generateSystemGeminiJson(String systemInstruction, String promptText, String modelOverride) {
        if (systemApiKey == null || systemApiKey.isBlank()) {
            log.warn("[AI-RAG-SYSTEM] Chưa cấu hình GEMINI_API_KEY hệ thống (gemini.api-key).");
            return null;
        }

        try {
            Map<String, Object> reqBody = new HashMap<>();
            if (systemInstruction != null && !systemInstruction.isBlank()) {
                reqBody.put("systemInstruction", Map.of("parts", List.of(Map.of("text", systemInstruction))));
            }
            reqBody.put("contents", List.of(Map.of("role", "user", "parts", List.of(Map.of("text", promptText)))));
            reqBody.put("generationConfig", Map.of(
                    "temperature", 0.2,
                    "maxOutputTokens", 4096,
                    "responseMimeType", "application/json"
            ));

            String rawModel = (modelOverride != null && !modelOverride.isBlank()) ? modelOverride : systemModel;
            String targetModel = sanitizeModelName(rawModel);
            String url = String.format("https://generativelanguage.googleapis.com/v1beta/models/%s:generateContent?key=%s",
                    targetModel, systemApiKey.trim());

            String jsonPayload = objectMapper.writeValueAsString(reqBody);
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(jsonPayload, StandardCharsets.UTF_8))
                    .timeout(Duration.ofSeconds(60))
                    .build();

            long t0 = System.currentTimeMillis();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            long elapsedMs = System.currentTimeMillis() - t0;
            if (response.statusCode() == 200) {
                JsonNode root = objectMapper.readTree(response.body());
                JsonNode usage = root.path("usageMetadata");
                if (!usage.isMissingNode()) {
                    log.info("[AI-RAG-SYSTEM] Metrics | model={} | totalMs={} | promptTokens={} | outputTokens={} | totalTokens={}",
                            targetModel, elapsedMs, usage.path("promptTokenCount").asInt(-1),
                            usage.path("candidatesTokenCount").asInt(-1), usage.path("totalTokenCount").asInt(-1));
                }
                JsonNode textNode = root.path("candidates").path(0).path("content").path("parts").path(0).path("text");
                if (!textNode.isMissingNode()) {
                    return textNode.asText();
                }
            } else {
                log.warn("[AI-RAG-SYSTEM] Gemini generateContent trả lỗi HTTP {}: {}", response.statusCode(), response.body());
            }
        } catch (Exception e) {
            log.error("[AI-RAG-SYSTEM] Lỗi khi gọi System Gemini: {}", e.getMessage(), e);
        }
        return null;
    }

    /**
     * Synchronous JSON generation using Gemini generateContent API (or OpenAI if configured).
     * Enforces valid structured JSON response.
     */
    public String generateSyncJson(String systemInstruction, String promptText, String username) {
        ResolvedConfig config = resolveConfig(username, "RAG_MATERIAL", null, null);
        if (config == null || config.apiKey() == null || config.apiKey().isBlank()) {
            log.warn("[AI-SYNC] Không tìm thấy API Key để gọi AI.");
            return null;
        }

        try {
            if (config.provider() == AiProvider.OPENAI || config.provider() == AiProvider.DEEPSEEK || config.provider() == AiProvider.CUSTOM) {
                String baseUrl = config.baseUrl() != null && !config.baseUrl().isBlank()
                        ? config.baseUrl().replaceAll("/+$", "") + "/chat/completions"
                        : "https://api.openai.com/v1/chat/completions";

                List<Map<String, String>> messages = new ArrayList<>();
                if (systemInstruction != null && !systemInstruction.isBlank()) {
                    messages.add(Map.of("role", "system", "content", systemInstruction));
                }
                messages.add(Map.of("role", "user", "content", promptText));

                Map<String, Object> reqBody = Map.of(
                        "model", config.model() != null ? config.model() : "gpt-4o-mini",
                        "messages", messages,
                        "temperature", 0.2,
                        "response_format", Map.of("type", "json_object")
                );

                String jsonPayload = objectMapper.writeValueAsString(reqBody);
                HttpRequest request = HttpRequest.newBuilder()
                        .uri(URI.create(baseUrl))
                        .header("Content-Type", "application/json")
                        .header("Authorization", "Bearer " + config.apiKey())
                        .POST(HttpRequest.BodyPublishers.ofString(jsonPayload, StandardCharsets.UTF_8))
                        .timeout(Duration.ofSeconds(60))
                        .build();

                HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
                if (response.statusCode() == 200) {
                    JsonNode root = objectMapper.readTree(response.body());
                    return root.path("choices").path(0).path("message").path("content").asText(null);
                } else {
                    log.warn("[AI-SYNC] OpenAI call failed {}: {}", response.statusCode(), response.body());
                }
                return null;
            }

            // Gemini generateContent
            Map<String, Object> reqBody = new HashMap<>();
            if (systemInstruction != null && !systemInstruction.isBlank()) {
                reqBody.put("systemInstruction", Map.of("parts", List.of(Map.of("text", systemInstruction))));
            }
            reqBody.put("contents", List.of(Map.of("role", "user", "parts", List.of(Map.of("text", promptText)))));
            reqBody.put("generationConfig", Map.of(
                    "temperature", 0.2,
                    "maxOutputTokens", 4096,
                    "responseMimeType", "application/json"
            ));

            String targetModel = sanitizeModelName(config.model());
            String url = String.format("https://generativelanguage.googleapis.com/v1beta/models/%s:generateContent?key=%s",
                    targetModel, config.apiKey().trim());

            String jsonPayload = objectMapper.writeValueAsString(reqBody);
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(jsonPayload, StandardCharsets.UTF_8))
                    .timeout(Duration.ofSeconds(60))
                    .build();

            long t0 = System.currentTimeMillis();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            long elapsedMs = System.currentTimeMillis() - t0;
            if (response.statusCode() == 200) {
                JsonNode root = objectMapper.readTree(response.body());
                JsonNode usage = root.path("usageMetadata");
                if (!usage.isMissingNode()) {
                    log.info("[AI-RAG-SYSTEM] Metrics | model={} | totalMs={} | promptTokens={} | outputTokens={} | totalTokens={}",
                            targetModel, elapsedMs, usage.path("promptTokenCount").asInt(-1),
                            usage.path("candidatesTokenCount").asInt(-1), usage.path("totalTokenCount").asInt(-1));
                }
                JsonNode textNode = root.path("candidates").path(0).path("content").path("parts").path(0).path("text");
                if (!textNode.isMissingNode()) {
                    return textNode.asText();
                }
            } else {
                log.warn("[AI-SYNC] Gemini generateContent failed {}: {}", response.statusCode(), response.body());
            }
        } catch (Exception e) {
            log.error("[AI-SYNC] Lỗi khi gọi generateSyncJson: {}", e.getMessage(), e);
        }
        return null;
    }

    private ResolvedConfig resolveConfig(String username, String contentType, Long reqCredentialId, String reqModelName) {
        if (username != null && !username.isBlank()) {
            Optional<User> userOpt = userRepository.findByUsername(username);
            if (userOpt.isPresent()) {
                Long userId = userOpt.get().getId();

                // 1. Nếu client chỉ định rõ credentialId
                if (reqCredentialId != null) {
                    Optional<UserAiCredential> credOpt = credentialRepository.findByIdAndUserId(reqCredentialId, userId);
                    if (credOpt.isPresent() && credOpt.get().isActive()) {
                        return toResolvedConfig(credOpt.get(), reqModelName, 0.5, 4096);
                    }
                }

                // 2. Lấy cấu hình phân công theo taskType trong bảng UserAiModelConfig
                Optional<UserAiModelConfig> modelOpt = modelConfigService.getEffectiveConfig(userId, contentType);
                if (modelOpt.isPresent() && modelOpt.get().getCredential() != null && modelOpt.get().getCredential().isActive()) {
                    String effModel = reqModelName != null && !reqModelName.isBlank() ? reqModelName : modelOpt.get().getModelName();
                    return toResolvedConfig(modelOpt.get().getCredential(), effModel,
                            modelOpt.get().getTemperature(), modelOpt.get().getMaxTokens());
                }

                // 3. Fallback lấy credential kích hoạt đầu tiên của user
                List<UserAiCredential> activeCreds = credentialRepository.findActiveByUserId(userId);
                if (!activeCreds.isEmpty()) {
                    return toResolvedConfig(activeCreds.get(0), reqModelName, 0.5, 4096);
                }
            }
        }
        if (systemApiKey != null && !systemApiKey.isBlank()) {
            String effModel = reqModelName != null && !reqModelName.isBlank() ? reqModelName : systemModel;
            return new ResolvedConfig(AiProvider.GEMINI, systemApiKey.trim(), effModel, null, 0.5, 4096);
        }
        return null;
    }

    private ResolvedConfig toResolvedConfig(UserAiCredential cred, String model, Double temp, Integer maxTokens) {
        String decryptedKey = cryptoService.decrypt(cred.getEncryptedApiKey(), cred.getEncryptionIv());
        String effectiveModel = model != null && !model.isBlank() ? model :
                (cred.getProvider() == AiProvider.GEMINI ? "gemini-2.5-flash" : "gpt-4o-mini");
        return new ResolvedConfig(cred.getProvider(), decryptedKey, effectiveModel, cred.getBaseUrl(), temp, maxTokens);
    }

    private void executeGeminiStreaming(ResolvedConfig config, String promptText, SseEmitter emitter, String traceId, long startTime, AtomicBoolean isCancelled) {
        try {
            if (isCancelled != null && isCancelled.get()) return;

            Map<String, Object> reqBody = Map.of(
                    "contents", List.of(Map.of("role", "user", "parts", List.of(Map.of("text", promptText)))),
                    "generationConfig", Map.of("temperature", config.temperature(), "maxOutputTokens", config.maxTokens())
            );
            String jsonPayload = objectMapper.writeValueAsString(reqBody);
            String targetModel = sanitizeModelName(config.model());

            HttpResponse<InputStream> response = executeGeminiRequest(targetModel, jsonPayload, config.apiKey(), traceId);

            if (response == null || response.statusCode() != 200) {
                int code = response != null ? response.statusCode() : 500;
                String err = readResponseBody(response);
                emitter.send(SseEmitter.event().data("<p><strong>Lỗi Gemini (HTTP " + code + "):</strong> " + err + "</p>"));
                emitter.complete();
                return;
            }

            streamGeminiChunks(response.body(), emitter, traceId, startTime, isCancelled);
            emitter.complete();
        } catch (InterruptedException e) {
            log.info("[AI-TRACE][{}] Gemini request bị ngắt (Interrupted): client đã dừng", traceId);
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            if (isCancelled != null && isCancelled.get()) {
                log.info("[AI-TRACE][{}] Gemini streaming đã hủy bởi client", traceId);
                return;
            }
            log.error("[AI-TRACE][{}] Gemini streaming failed: {}", traceId, e.getMessage());
            try { emitter.completeWithError(e); } catch (Exception ignored) {}
        }
    }

    private HttpResponse<InputStream> executeGeminiRequest(String model, String payload, String key, String traceId) throws Exception {
        String url = String.format("https://generativelanguage.googleapis.com/v1beta/models/%s:streamGenerateContent?alt=sse&key=%s",
                model, key.trim());
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(payload, StandardCharsets.UTF_8))
                .timeout(Duration.ofSeconds(180))
                .build();
        return httpClient.send(request, HttpResponse.BodyHandlers.ofInputStream());
    }

    private void streamGeminiChunks(InputStream is, SseEmitter emitter, String traceId, long startTime, AtomicBoolean isCancelled) throws Exception {
        long firstTokenMs = -1L;
        int promptTokens = -1;
        int outputTokens = -1;
        int totalTokens = -1;
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (isCancelled != null && isCancelled.get()) {
                    log.info("[AI-TRACE][{}] Client đã dừng. Hủy đọc stream Gemini.", traceId);
                    break;
                }
                if (Thread.currentThread().isInterrupted()) {
                    log.info("[AI-TRACE][{}] Thread bị ngắt. Hủy đọc stream Gemini.", traceId);
                    break;
                }
                String trimmed = line.trim();
                if (!trimmed.startsWith("data:")) continue;
                String data = trimmed.substring(trimmed.indexOf("data:") + 5).trim();
                if ("[DONE]".equalsIgnoreCase(data)) break;
                if (data.isEmpty()) continue;

                try {
                    JsonNode root = objectMapper.readTree(data);

                    if (root.has("error")) {
                        String errMsg = root.path("error").path("message").asText("Lỗi không xác định từ Gemini");
                        int errCode = root.path("error").path("code").asInt(500);
                        log.error("[AI-TRACE][{}] Gemini stream error HTTP {}: {}", traceId, errCode, errMsg);
                        emitter.send(SseEmitter.event().data("<p class=\"text-rose-600\"><strong>Lỗi Gemini (" + errCode + "):</strong> " + errMsg + "</p>"));
                        return;
                    }

                    JsonNode usage = root.path("usageMetadata");
                    if (!usage.isMissingNode() && usage.isObject()) {
                        if (usage.has("promptTokenCount")) promptTokens = usage.path("promptTokenCount").asInt(promptTokens);
                        if (usage.has("candidatesTokenCount")) outputTokens = usage.path("candidatesTokenCount").asInt(outputTokens);
                        if (usage.has("totalTokenCount")) totalTokens = usage.path("totalTokenCount").asInt(totalTokens);
                    }

                    JsonNode candidate = root.path("candidates").path(0);
                    if (candidate.has("finishReason")) {
                        String finishReason = candidate.path("finishReason").asText();
                        if (!finishReason.isBlank() && !"STOP".equalsIgnoreCase(finishReason) && !"null".equalsIgnoreCase(finishReason)) {
                            log.warn("[AI-TRACE][{}] Gemini stream candidate finishReason: {}", traceId, finishReason);
                            if ("MAX_TOKENS".equalsIgnoreCase(finishReason)) {
                                emitter.send("\n<p class=\"text-amber-600 text-[11px] italic mt-2\">⚠ Nội dung bị ngắt do vượt quá giới hạn token (MAX_TOKENS). Vui lòng chọn Max Tokens cao hơn (8,192 tokens) trong Tùy chỉnh mô hình.</p>");
                            } else if ("SAFETY".equalsIgnoreCase(finishReason)) {
                                emitter.send("\n<p class=\"text-rose-600 text-[11px] italic mt-2\">⚠ Nội dung bị dừng bởi bộ lọc an toàn của mô hình (SAFETY).</p>");
                            }
                        }
                    }

                    JsonNode parts = candidate.path("content").path("parts");
                    if (parts.isArray() && !parts.isEmpty()) {
                        for (JsonNode part : parts) {
                            String chunk = part.path("text").asText("");
                            if (!chunk.isEmpty()) {
                                if (isCancelled != null && isCancelled.get()) break;
                                if (firstTokenMs < 0) {
                                    firstTokenMs = System.currentTimeMillis() - startTime;
                                }
                                emitter.send(chunk);
                            }
                        }
                    }
                } catch (IOException | IllegalStateException e) {
                    log.info("[AI-TRACE][{}] Emitter client đã ngắt kết nối ({}). Hủy đọc stream Gemini.", traceId, e.getMessage());
                    if (isCancelled != null) isCancelled.set(true);
                    break;
                } catch (Exception e) {
                    log.warn("[AI-TRACE][{}] Error parsing SSE line [{}]: {}", traceId, data, e.getMessage());
                }
            }
            long totalMs = System.currentTimeMillis() - startTime;
            log.info("[AI-TRACE][{}] Metrics | ttftMs={} | totalMs={} | promptTokens={} | outputTokens={} | totalTokens={}",
                    traceId, firstTokenMs, totalMs, promptTokens, outputTokens, totalTokens);
            if (isCancelled == null || !isCancelled.get()) {
                try {
                    String usageJson = String.format(
                            "{\"traceId\":\"%s\",\"ttftMs\":%d,\"totalMs\":%d,\"promptTokens\":%d,\"outputTokens\":%d,\"totalTokens\":%d}",
                            traceId, firstTokenMs, totalMs, promptTokens, outputTokens, totalTokens);
                    emitter.send(SseEmitter.event().comment("ai-usage " + usageJson));
                } catch (Exception ignored) {}
            }
        }
    }

    private String sanitizeModelName(String raw) {
        if (raw == null || raw.isBlank()) return "gemini-2.5-flash";
        String t = raw.trim();
        return t.startsWith("models/") ? t.substring(7) : t;
    }

    private String readResponseBody(HttpResponse<InputStream> res) {
        if (res == null || res.body() == null) return "Unknown";
        try (InputStream is = res.body()) { return new String(is.readAllBytes(), StandardCharsets.UTF_8); }
        catch (Exception e) { return "Error reading body"; }
    }

    private void streamMockResponse(SseEmitter emitter) {
        try {
            String mock = "<p><strong>Kết quả giả lập:</strong> Bạn chưa thiết lập API Key cá nhân và hệ thống chưa có default key. Vui lòng vào Cài đặt để thêm API Key.</p>";
            emitter.send(mock);
            emitter.complete();
        } catch (Exception e) {
            try { emitter.completeWithError(e); } catch (Exception ignored) {}
        }
    }
}
