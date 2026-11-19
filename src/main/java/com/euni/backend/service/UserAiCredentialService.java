package com.euni.backend.service;

import com.euni.backend.dto.UserAiCredentialDto;
import com.euni.backend.dto.request.TestConnectionRequest;
import com.euni.backend.dto.request.UserAiCredentialRequest;
import com.euni.backend.dto.response.TestConnectionResponse;
import com.euni.backend.entity.User;
import com.euni.backend.entity.UserAiCredential;
import com.euni.backend.entity.enums.AiProvider;
import com.euni.backend.repository.UserAiCredentialRepository;
import com.euni.backend.repository.UserRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
@Service
@RequiredArgsConstructor
public class UserAiCredentialService {

    @Value("${gemini.api-key:}")
    private String systemApiKey;

    private final UserAiCredentialRepository credentialRepository;
    private final UserRepository userRepository;
    private final CryptoService cryptoService;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    private record CacheEntry(List<String> models, long expiresAt) {}
    private final Map<String, CacheEntry> modelCache = new ConcurrentHashMap<>();
    private static final long CACHE_TTL_MS = 60 * 60 * 1000L; // 1 hour cache

    @Transactional(readOnly = true)
    public List<UserAiCredentialDto> getCredentialsByUsername(String username) {
        User user = getUserByUsername(username);
        return credentialRepository.findByUserIdAndDeletedFalse(user.getId())
                .stream()
                .map(this::toDto)
                .toList();
    }

    @Transactional
    public UserAiCredentialDto createCredential(String username, UserAiCredentialRequest req) {
        if (req.getApiKey() == null || req.getApiKey().trim().isEmpty()) {
            throw new IllegalArgumentException("API Key không được để trống");
        }
        User user = getUserByUsername(username);

        CryptoService.EncryptedResult encrypted = cryptoService.encrypt(req.getApiKey().trim());

        UserAiCredential credential = UserAiCredential.builder()
                .user(user)
                .provider(req.getProvider())
                .keyAlias(req.getKeyAlias().trim())
                .encryptedApiKey(encrypted.ciphertext())
                .encryptionIv(encrypted.iv())
                .baseUrl(req.getBaseUrl() != null && !req.getBaseUrl().trim().isEmpty() ? req.getBaseUrl().trim() : null)
                .active(req.getActive() != null ? req.getActive() : true)
                .build();

        UserAiCredential saved = credentialRepository.save(credential);
        return toDto(saved);
    }

    @Transactional
    public UserAiCredentialDto updateCredential(String username, Long id, UserAiCredentialRequest req) {
        User user = getUserByUsername(username);
        UserAiCredential credential = credentialRepository.findByIdAndUserId(id, user.getId())
                .orElseThrow(() -> new RuntimeException("Không tìm thấy cấu hình API Key"));

        credential.setKeyAlias(req.getKeyAlias().trim());
        if (req.getProvider() != null) {
            credential.setProvider(req.getProvider());
        }
        if (req.getBaseUrl() != null) {
            credential.setBaseUrl(req.getBaseUrl().trim().isEmpty() ? null : req.getBaseUrl().trim());
        }
        if (req.getActive() != null) {
            credential.setActive(req.getActive());
        }

        if (req.getApiKey() != null && !req.getApiKey().trim().isEmpty()) {
            CryptoService.EncryptedResult encrypted = cryptoService.encrypt(req.getApiKey().trim());
            credential.setEncryptedApiKey(encrypted.ciphertext());
            credential.setEncryptionIv(encrypted.iv());
        }

        UserAiCredential saved = credentialRepository.save(credential);
        return toDto(saved);
    }

    @Transactional
    public void deleteCredential(String username, Long id) {
        User user = getUserByUsername(username);
        UserAiCredential credential = credentialRepository.findByIdAndUserId(id, user.getId())
                .orElseThrow(() -> new RuntimeException("Không tìm thấy cấu hình API Key"));
        credential.setDeleted(true);
        credentialRepository.save(credential);
    }

    public TestConnectionResponse testConnection(String username, TestConnectionRequest req) {
        String effectiveApiKey = req.getApiKey();
        String effectiveBaseUrl = req.getBaseUrl();
        AiProvider provider = req.getProvider();

        if ((effectiveApiKey == null || effectiveApiKey.trim().isEmpty()) && req.getCredentialId() != null) {
            User user = getUserByUsername(username);
            UserAiCredential credential = credentialRepository.findByIdAndUserId(req.getCredentialId(), user.getId())
                    .orElseThrow(() -> new RuntimeException("Không tìm thấy cấu hình lưu trữ"));
            effectiveApiKey = cryptoService.decrypt(credential.getEncryptedApiKey(), credential.getEncryptionIv());
            if (provider == null) {
                provider = credential.getProvider();
            }
            if (effectiveBaseUrl == null) {
                effectiveBaseUrl = credential.getBaseUrl();
            }
        }

        if (effectiveApiKey == null || effectiveApiKey.trim().isEmpty()) {
            return TestConnectionResponse.builder()
                    .success(false)
                    .message("Thiếu API Key để kiểm tra kết nối")
                    .build();
        }

        long start = System.currentTimeMillis();
        try {
            if (provider == null) {
                provider = AiProvider.GEMINI;
            }

            return switch (provider) {
                case GEMINI -> testGemini(effectiveApiKey.trim(), start);
                case OPENAI, DEEPSEEK, CUSTOM -> testOpenAiCompatible(effectiveApiKey.trim(), effectiveBaseUrl, provider, start);
                case ANTHROPIC -> testAnthropic(effectiveApiKey.trim(), start);
            };
        } catch (Exception e) {
            long latency = System.currentTimeMillis() - start;
            log.error("Test connection failed for provider {}: {}", provider, e.getMessage());
            return TestConnectionResponse.builder()
                    .success(false)
                    .latencyMs(latency)
                    .message("Kết nối thất bại: " + e.getMessage())
                    .build();
        }
    }

    @Transactional(readOnly = true)
    public List<String> fetchAvailableModels(String username, Long credentialId) {
        return fetchAvailableModels(username, credentialId, false);
    }

    @Transactional(readOnly = true)
    public List<String> fetchAvailableModels(String username, Long credentialId, boolean forceRefresh) {
        String cacheKey = "cred:" + credentialId;
        if (!forceRefresh) {
            CacheEntry cached = modelCache.get(cacheKey);
            if (cached != null && cached.expiresAt() > System.currentTimeMillis() && !cached.models().isEmpty()) {
                return cached.models();
            }
        } else {
            modelCache.remove(cacheKey);
        }

        User user = getUserByUsername(username);
        UserAiCredential credential = credentialRepository.findByIdAndUserId(credentialId, user.getId())
                .orElseThrow(() -> new RuntimeException("Không tìm thấy cấu hình API Key"));

        String apiKey = cryptoService.decrypt(credential.getEncryptedApiKey(), credential.getEncryptionIv());
        List<String> models = queryModelsByProvider(apiKey, credential.getBaseUrl(), credential.getProvider());
        if (models.isEmpty()) {
            models = getDefaultModels(credential.getProvider());
        }

        modelCache.put(cacheKey, new CacheEntry(models, System.currentTimeMillis() + CACHE_TTL_MS));
        return models;
    }

    @Transactional(readOnly = true)
    public List<String> fetchAvailableModelsByProvider(String username, AiProvider provider) {
        return fetchAvailableModelsByProvider(username, provider, false);
    }

    @Transactional(readOnly = true)
    public List<String> fetchAvailableModelsByProvider(String username, AiProvider provider, boolean forceRefresh) {
        String cacheKey = "prov:" + (username != null ? username : "sys") + ":" + provider;
        if (!forceRefresh) {
            CacheEntry cached = modelCache.get(cacheKey);
            if (cached != null && cached.expiresAt() > System.currentTimeMillis() && !cached.models().isEmpty()) {
                return cached.models();
            }
        } else {
            modelCache.remove(cacheKey);
        }

        List<String> models = new ArrayList<>();
        if (username != null) {
            try {
                User user = getUserByUsername(username);
                var activeOpt = credentialRepository.findFirstActiveByUserIdAndProvider(user.getId(), provider);
                if (activeOpt.isPresent()) {
                    return fetchAvailableModels(username, activeOpt.get().getId(), forceRefresh);
                }
            } catch (Exception e) {
                log.warn("Lỗi khi tìm key của user {}: {}", username, e.getMessage());
            }
        }

        if (provider == AiProvider.GEMINI && systemApiKey != null && !systemApiKey.trim().isEmpty()) {
            try {
                models = queryGeminiModels(systemApiKey.trim());
            } catch (Exception e) {
                log.warn("Lỗi khi gọi model từ system key Gemini: {}", e.getMessage());
            }
        }

        if (models.isEmpty()) {
            models = getDefaultModels(provider);
        }

        modelCache.put(cacheKey, new CacheEntry(models, System.currentTimeMillis() + CACHE_TTL_MS));
        return models;
    }

    public List<String> queryModelsByProvider(String apiKey, String baseUrl, AiProvider provider) {
        try {
            return switch (provider) {
                case GEMINI -> queryGeminiModels(apiKey);
                case OPENAI, DEEPSEEK, CUSTOM -> queryOpenAiCompatibleModels(apiKey, baseUrl, provider);
                case ANTHROPIC -> queryAnthropicModels(apiKey);
            };
        } catch (Exception e) {
            log.error("Lỗi khi truy vấn danh sách models từ {}: {}", provider, e.getMessage());
            return getDefaultModels(provider);
        }
    }

    private List<String> queryGeminiModels(String apiKey) throws Exception {
        String url = "https://generativelanguage.googleapis.com/v1beta/models?key=" + apiKey;
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .GET()
                .timeout(Duration.ofSeconds(10))
                .build();
        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (response.statusCode() == 200) {
            return parseGeminiModels(response.body());
        }
        log.warn("Gemini /models trả về HTTP {}: {}", response.statusCode(), sanitizeErrorMessage(response.body()));
        return new ArrayList<>();
    }

    private List<String> queryOpenAiCompatibleModels(String apiKey, String baseUrl, AiProvider provider) throws Exception {
        String targetUrl = (baseUrl != null && !baseUrl.trim().isEmpty())
                ? (baseUrl.endsWith("/") ? baseUrl + "models" : baseUrl + "/models")
                : (provider == AiProvider.DEEPSEEK ? "https://api.deepseek.com/v1/models" : "https://api.openai.com/v1/models");

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(targetUrl))
                .header("Authorization", "Bearer " + apiKey)
                .GET()
                .timeout(Duration.ofSeconds(10))
                .build();
        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (response.statusCode() == 200) {
            return parseOpenAiModels(response.body(), provider);
        }
        log.warn("{} /models trả về HTTP {}: {}", provider, response.statusCode(), sanitizeErrorMessage(response.body()));
        return new ArrayList<>();
    }

    private List<String> queryAnthropicModels(String apiKey) throws Exception {
        String url = "https://api.anthropic.com/v1/models";
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .header("x-api-key", apiKey)
                .header("anthropic-version", "2023-06-01")
                .GET()
                .timeout(Duration.ofSeconds(10))
                .build();
        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (response.statusCode() == 200) {
            return parseAnthropicModels(response.body());
        }
        log.warn("Anthropic /models trả về HTTP {}: {}", response.statusCode(), sanitizeErrorMessage(response.body()));
        return new ArrayList<>();
    }

    private List<String> parseGeminiModels(String responseBody) {
        List<String> models = new ArrayList<>();
        try {
            JsonNode root = objectMapper.readTree(responseBody);
            JsonNode modelsArr = root.path("models");
            if (modelsArr.isArray()) {
                for (JsonNode m : modelsArr) {
                    String name = m.path("name").asText("").replace("models/", "");
                    boolean canGenerate = false;
                    JsonNode methods = m.path("supportedGenerationMethods");
                    if (methods.isArray()) {
                        for (JsonNode met : methods) {
                            if ("generateContent".equalsIgnoreCase(met.asText())) {
                                canGenerate = true;
                                break;
                            }
                        }
                    } else if (name.contains("gemini")) {
                        canGenerate = true;
                    }
                    if (canGenerate && !name.contains("embedding") && !name.contains("aqa")) {
                        models.add(name);
                    }
                }
            }
        } catch (Exception e) {
            log.warn("Parse Gemini models error: {}", e.getMessage());
        }
        models.sort((a, b) -> {
            int pA = getGeminiPriority(a);
            int pB = getGeminiPriority(b);
            return pA != pB ? Integer.compare(pA, pB) : a.compareTo(b);
        });
        return models;
    }

    private int getGeminiPriority(String name) {
        if (name.contains("2.5")) return 1;
        if (name.contains("2.0-flash")) return 2;
        if (name.contains("2.0")) return 3;
        if (name.contains("1.5-pro")) return 4;
        if (name.contains("1.5-flash")) return 5;
        return 10;
    }

    private List<String> parseOpenAiModels(String responseBody, AiProvider provider) {
        List<String> models = new ArrayList<>();
        try {
            JsonNode root = objectMapper.readTree(responseBody);
            JsonNode dataArr = root.path("data");
            if (dataArr.isArray()) {
                for (JsonNode m : dataArr) {
                    String id = m.path("id").asText("");
                    if (id.isBlank()) continue;
                    if (provider == AiProvider.DEEPSEEK) {
                        models.add(id);
                    } else if (provider == AiProvider.OPENAI) {
                        boolean isChat = (id.startsWith("gpt-") || id.startsWith("o1") || id.startsWith("o3") || id.startsWith("chatgpt"))
                                && !id.contains("realtime") && !id.contains("audio") && !id.contains("transcription")
                                && !id.contains("search") && !id.contains("instruct");
                        if (isChat) {
                            models.add(id);
                        }
                    } else {
                        models.add(id);
                    }
                }
            }
        } catch (Exception e) {
            log.warn("Parse OpenAI models error: {}", e.getMessage());
        }
        models.sort((a, b) -> {
            int pA = getOpenAiPriority(a);
            int pB = getOpenAiPriority(b);
            return pA != pB ? Integer.compare(pA, pB) : a.compareTo(b);
        });
        return models;
    }

    private int getOpenAiPriority(String name) {
        if (name.contains("reasoner") || name.contains("r1")) return 1;
        if (name.equals("gpt-4o")) return 1;
        if (name.equals("gpt-4o-mini")) return 2;
        if (name.contains("chat") || name.contains("v3")) return 2;
        if (name.startsWith("o3")) return 3;
        if (name.startsWith("o1")) return 4;
        if (name.startsWith("gpt-4-turbo")) return 5;
        if (name.startsWith("gpt-4")) return 6;
        if (name.startsWith("gpt-3.5")) return 7;
        return 10;
    }

    private List<String> parseAnthropicModels(String responseBody) {
        List<String> models = new ArrayList<>();
        try {
            JsonNode root = objectMapper.readTree(responseBody);
            JsonNode dataArr = root.path("data");
            if (dataArr.isArray()) {
                for (JsonNode m : dataArr) {
                    String id = m.path("id").asText("");
                    if (!id.isBlank() && id.contains("claude")) {
                        models.add(id);
                    }
                }
            }
        } catch (Exception e) {
            log.warn("Parse Anthropic models error: {}", e.getMessage());
        }
        models.sort((a, b) -> {
            int pA = getAnthropicPriority(a);
            int pB = getAnthropicPriority(b);
            return pA != pB ? Integer.compare(pA, pB) : a.compareTo(b);
        });
        return models;
    }

    private int getAnthropicPriority(String name) {
        if (name.contains("3-7-sonnet") || name.contains("3.7")) return 1;
        if (name.contains("3-5-sonnet") || name.contains("3.5-sonnet")) return 2;
        if (name.contains("3-5-haiku") || name.contains("3.5-haiku")) return 3;
        if (name.contains("opus")) return 4;
        return 10;
    }

    public List<String> getDefaultModels(AiProvider provider) {
        return switch (provider) {
            case GEMINI -> List.of("gemini-2.5-flash", "gemini-2.0-flash", "gemini-1.5-flash", "gemini-1.5-pro");
            case OPENAI -> List.of("gpt-4o", "gpt-4o-mini", "o3-mini", "gpt-4-turbo");
            case ANTHROPIC -> List.of("claude-3-5-sonnet-20241022", "claude-3-5-haiku-20241022", "claude-3-opus-20240229");
            case DEEPSEEK -> List.of("deepseek-chat", "deepseek-reasoner");
            case CUSTOM -> List.of("llama3.2", "qwen2.5", "deepseek-r1");
        };
    }

    private TestConnectionResponse testGemini(String apiKey, long startTime) throws Exception {
        String url = "https://generativelanguage.googleapis.com/v1beta/models?key=" + apiKey;
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .GET()
                .timeout(Duration.ofSeconds(10))
                .build();

        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        long latency = System.currentTimeMillis() - startTime;

        if (response.statusCode() == 200) {
            List<String> models = parseGeminiModels(response.body());
            return TestConnectionResponse.builder()
                    .success(true)
                    .latencyMs(latency)
                    .message("Kết nối Google Gemini thành công!")
                    .availableModels(models)
                    .build();
        } else {
            return TestConnectionResponse.builder()
                    .success(false)
                    .latencyMs(latency)
                    .message("Gemini phản hồi HTTP " + response.statusCode() + ": " + sanitizeErrorMessage(response.body()))
                    .build();
        }
    }

    private TestConnectionResponse testOpenAiCompatible(String apiKey, String baseUrl, AiProvider provider, long startTime) throws Exception {
        String targetUrl = (baseUrl != null && !baseUrl.trim().isEmpty())
                ? (baseUrl.endsWith("/") ? baseUrl + "models" : baseUrl + "/models")
                : (provider == AiProvider.DEEPSEEK ? "https://api.deepseek.com/v1/models" : "https://api.openai.com/v1/models");

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(targetUrl))
                .header("Authorization", "Bearer " + apiKey)
                .GET()
                .timeout(Duration.ofSeconds(10))
                .build();

        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        long latency = System.currentTimeMillis() - startTime;

        if (response.statusCode() == 200) {
            List<String> models = parseOpenAiModels(response.body(), provider);
            return TestConnectionResponse.builder()
                    .success(true)
                    .latencyMs(latency)
                    .message("Kết nối " + provider.name() + " thành công!")
                    .availableModels(models)
                    .build();
        } else {
            return TestConnectionResponse.builder()
                    .success(false)
                    .latencyMs(latency)
                    .message(provider.name() + " phản hồi HTTP " + response.statusCode() + ": " + sanitizeErrorMessage(response.body()))
                    .build();
        }
    }

    private TestConnectionResponse testAnthropic(String apiKey, long startTime) throws Exception {
        String url = "https://api.anthropic.com/v1/models";
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .header("x-api-key", apiKey)
                .header("anthropic-version", "2023-06-01")
                .GET()
                .timeout(Duration.ofSeconds(10))
                .build();

        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        long latency = System.currentTimeMillis() - startTime;

        if (response.statusCode() == 200) {
            List<String> models = parseAnthropicModels(response.body());
            return TestConnectionResponse.builder()
                    .success(true)
                    .latencyMs(latency)
                    .message("Kết nối Anthropic Claude thành công!")
                    .availableModels(models)
                    .build();
        } else {
            return TestConnectionResponse.builder()
                    .success(false)
                    .latencyMs(latency)
                    .message("Anthropic phản hồi HTTP " + response.statusCode() + ": " + sanitizeErrorMessage(response.body()))
                    .build();
        }
    }

    private String sanitizeErrorMessage(String body) {
        if (body == null || body.trim().isEmpty()) return "Unknown provider error";
        try {
            JsonNode root = objectMapper.readTree(body);
            if (root.has("error")) {
                JsonNode err = root.path("error");
                if (err.has("message")) return err.path("message").asText();
            }
        } catch (Exception ignored) {}
        return body.length() > 200 ? body.substring(0, 200) + "..." : body;
    }

    public User getUserByUsername(String username) {
        return userRepository.findByUsername(username)
                .orElseThrow(() -> new RuntimeException("User không tồn tại: " + username));
    }

    public UserAiCredentialDto toDto(UserAiCredential c) {
        String decrypted = null;
        try {
            decrypted = cryptoService.decrypt(c.getEncryptedApiKey(), c.getEncryptionIv());
        } catch (Exception ignored) {}

        return UserAiCredentialDto.builder()
                .id(c.getId())
                .provider(c.getProvider())
                .keyAlias(c.getKeyAlias())
                .maskedKey(decrypted != null ? CryptoService.maskApiKey(decrypted) : "********")
                .baseUrl(c.getBaseUrl())
                .active(c.isActive())
                .createdAt(c.getCreatedAt())
                .updatedAt(c.getUpdatedAt())
                .build();
    }
}
