package com.euni.backend.service;

import com.euni.backend.dto.request.RagMaterialRecommendRequest;
import com.euni.backend.dto.response.LibraryMaterialSearchResult;
import com.euni.backend.dto.response.RagMaterialRecommendResponse;
import com.euni.backend.entity.LibraryMaterial;
import com.euni.backend.repository.LibraryMaterialRepository;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class LibraryMaterialRagService {

    private final LibraryMaterialRepository materialRepository;
    private final GeminiEmbeddingService geminiEmbeddingService;
    private final GeminiAiService geminiAiService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    /**
     * Gợi ý học liệu:
     * - Luôn sử dụng GEMINI_API_KEY cấu hình cấp hệ thống cho các tác vụ RAG (embedding & LLM reference).
     * - Không phụ thuộc vào provider hay model do từng user tự chọn trong profile cá nhân.
     */
    @Transactional(readOnly = true)
    public List<RagMaterialRecommendResponse> recommendMaterials(RagMaterialRecommendRequest request) {
        boolean requireLibraryOnly = request.getRequireLibraryOnly() == null || request.getRequireLibraryOnly();

        if (requireLibraryOnly) {
            return recommendLibraryMaterialsViaRag(request);
        } else {
            return recommendExternalMaterialsViaGemini(request);
        }
    }

    /**
     * Case a: Bắt buộc sách trong thư viện trường (RAG).
     * 1. Sinh vector query bằng Gemini Embedding hệ thống (768 dims).
     * 2. Tìm kiếm Cosine trong PostgreSQL pgvector.
     * 3. Gọi Gemini Hệ thống phân tích đối chiếu với CLO để gán vai trò (main/reference) và lý do trích dẫn học thuật.
     */
    private List<RagMaterialRecommendResponse> recommendLibraryMaterialsViaRag(RagMaterialRecommendRequest request) {
        int limit = (request.getLimit() != null && request.getLimit() > 0) ? request.getLimit() : 6;
        String queryText = buildQueryText(request);
        if (queryText.isBlank()) {
            return Collections.emptyList();
        }

        // Luôn sử dụng System Key của Gemini
        long t0 = System.currentTimeMillis();
        String vectorString = geminiEmbeddingService.getEmbeddingVectorString(queryText, null);
        long t1 = System.currentTimeMillis();

        List<LibraryMaterialSearchResult> rawResults;
        if (vectorString != null && !vectorString.isBlank() && materialRepository.countWithEmbeddings() > 0) {
            log.info("[RAG-MATERIAL] Thực hiện Gemini Vector Search cho môn: '{}'", request.getCourseName());
            if (request.getMajorFilter() != null && !request.getMajorFilter().isBlank()) {
                rawResults = materialRepository.searchByVectorAndMajor(vectorString, request.getMajorFilter(), limit);
            } else {
                rawResults = materialRepository.searchByVector(vectorString, limit);
            }
        } else {
            log.info("[RAG-MATERIAL] Thực hiện Keyword Search fallback cho môn: '{}'", request.getCourseName());
            String keyword = (request.getCourseName() != null && !request.getCourseName().isBlank())
                    ? request.getCourseName() : queryText;
            rawResults = materialRepository.searchByKeyword(keyword, limit);
        }
        long t2 = System.currentTimeMillis();

        if (rawResults.isEmpty()) {
            log.info("[RAG-METRICS] endpoint=recommend | embedMs={} | vectorMs={} | enrichMs=0 | totalMs={} | hits=0",
                    t1 - t0, t2 - t1, t2 - t0);
            return Collections.emptyList();
        }

        List<RagMaterialRecommendResponse> baseResponses = new ArrayList<>(rawResults.stream().map(r -> mapToResponse(r, request)).toList());

        // Gọi Gemini Hệ thống để tinh chỉnh và sinh lý do học thuật chuẩn mực từ danh sách sách thư viện
        try {
            enrichWithGeminiAcademicEvaluation(request, baseResponses);
        } catch (Exception e) {
            log.warn("[RAG-ENRICH] Không thể gọi Gemini làm giàu reference: {}", e.getMessage());
        }
        long t3 = System.currentTimeMillis();
        log.info("[RAG-METRICS] endpoint=recommend | embedMs={} | vectorMs={} | enrichMs={} | totalMs={} | hits={}",
                t1 - t0, t2 - t1, t3 - t2, t3 - t0, baseResponses.size());

        return baseResponses;
    }

    /**
     * Case b: Không bắt buộc sách trong trường -> Gọi trực tiếp Gemini Hệ thống để đề xuất giáo trình/sách thật, chống ảo giác.
     */
    private List<RagMaterialRecommendResponse> recommendExternalMaterialsViaGemini(RagMaterialRecommendRequest request) {
        log.info("[RAG-EXTERNAL] Đề xuất giáo trình/sách thật bên ngoài cho môn: '{}' qua System Gemini", request.getCourseName());

        String systemPrompt = """
            BẠN LÀ CHUYÊN GIA THƯ VIỆN VÀ THẨM ĐỊNH HỌC THUẬT ĐẠI HỌC CỦA BỘ GIÁO DỤC.
            Nhiệm vụ: Đề xuất danh mục Giáo trình chính (main) và Tài liệu tham khảo (reference) phù hợp nhất cho môn học.

            QUY TẮC BẮT BUỘC VỀ TÍNH XÁC THỰC (CHỐNG BỊA ĐẶT / ANTI-HALLUCINATION):
            1. TUYỆT ĐỐI CHỈ ĐỀ XUẤT SÁCH THẬT, TÁC GIẢ THẬT, NHÀ XUẤT BẢN THẬT ĐÃ ĐƯỢC XUẤT BẢN THỰC TẾ TRONG NƯỚC HOẶC QUỐC TẾ.
            2. Ưu tiên các giáo trình kinh điển của các trường đại học uy tín (ĐHQG, ĐH Bách Khoa, NEU, v.v.) hoặc sách chuyên khảo quốc tế tiêu chuẩn (Pearson, McGraw-Hill, O'Reilly, Springer, Wiley, MIT Press, Cambridge).
            3. TUYỆT ĐỐI KHÔNG TỰ NGHĨ TÊN SÁCH HOẶC GHÉP TÁC GIẢ. Nếu không chắc chắn, hãy chỉ chọn cuốn sách chuẩn mực có thật.
            4. Phân bổ rõ: Ít nhất 1-2 giáo trình chính (main) và 2-4 tài liệu tham khảo (reference).
            5. Trả về đúng định dạng JSON:
            {
              "materials": [
                {
                  "title": "Tên chính xác của cuốn sách",
                  "author": "Tên tác giả",
                  "publisher": "Nhà xuất bản",
                  "publishYear": "Năm xuất bản (VD: 2022)",
                  "suggestedRole": "main" hoặc "reference",
                  "relevanceReason": "Lý do cụ thể vì sao sách phù hợp với chuẩn đầu ra CLO của môn",
                  "description": "Tóm tắt ngắn gọn nội dung sách"
                }
              ]
            }
            """;

        StringBuilder userPrompt = new StringBuilder();
        userPrompt.append("Thông tin môn học cần gợi ý học liệu:\n");
        userPrompt.append("- Tên môn học: ").append(request.getCourseName()).append("\n");
        if (request.getCourseDescription() != null && !request.getCourseDescription().isBlank()) {
            userPrompt.append("- Mô tả môn học: ").append(request.getCourseDescription()).append("\n");
        }
        if (request.getClos() != null && !request.getClos().isEmpty()) {
            userPrompt.append("- Chuẩn đầu ra (CLO): ").append(String.join("; ", request.getClos())).append("\n");
        }
        if (request.getMajorFilter() != null && !request.getMajorFilter().isBlank()) {
            userPrompt.append("- Ngành/Chuyên ngành: ").append(request.getMajorFilter()).append("\n");
        }
        if (request.getUserPrompt() != null && !request.getUserPrompt().isBlank()) {
            userPrompt.append("- Yêu cầu định hướng cụ thể của giảng viên: ").append(request.getUserPrompt()).append("\n");
        }
        int count = request.getLimit() != null && request.getLimit() > 0 ? request.getLimit() : 6;
        userPrompt.append("- Số lượng cuốn sách đề xuất: ").append(count);

        String jsonResp = geminiAiService.generateSystemGeminiJson(systemPrompt, userPrompt.toString());
        if (jsonResp == null || jsonResp.isBlank()) {
            log.warn("[RAG-EXTERNAL] Gemini Hệ thống không trả về dữ liệu đề xuất sách bên ngoài.");
            return Collections.emptyList();
        }

        List<RagMaterialRecommendResponse> results = new ArrayList<>();
        try {
            JsonNode root = objectMapper.readTree(jsonResp);
            JsonNode materialsNode = root.has("materials") ? root.path("materials") : root;
            if (materialsNode.isArray()) {
                long tempId = -1;
                for (JsonNode m : materialsNode) {
                    String title = m.path("title").asText("");
                    if (title.isBlank()) continue;
                    results.add(RagMaterialRecommendResponse.builder()
                            .id(tempId--)
                            .bookCode("EXT-" + Math.abs(tempId))
                            .title(title)
                            .author(m.path("author").asText("N/A"))
                            .publisher(m.path("publisher").asText("N/A"))
                            .publishYear(m.path("publishYear").asText(""))
                            .shelfCode("N/A")
                            .ddcCode("N/A")
                            .description(m.path("description").asText(""))
                            .subjects(Collections.emptyList())
                            .suggestedRole(m.path("suggestedRole").asText("reference"))
                            .similarityScore(1.0)
                            .relevanceReason(m.path("relevanceReason").asText("Giáo trình/chuyên khảo chuẩn mực theo khuyến nghị chuyên gia"))
                            .libraryLocation("Tài liệu chuẩn mực bên ngoài thư viện trường")
                            .build());
                }
            }
        } catch (Exception e) {
            log.error("[RAG-EXTERNAL] Lỗi bóc tách JSON từ System Gemini: {}", e.getMessage());
        }

        return results;
    }

    private void enrichWithGeminiAcademicEvaluation(RagMaterialRecommendRequest request, List<RagMaterialRecommendResponse> list) {
        if (list == null || list.isEmpty()) return;

        StringBuilder sb = new StringBuilder();
        sb.append("Môn học: ").append(request.getCourseName()).append("\n");
        if (request.getClos() != null && !request.getClos().isEmpty()) {
            sb.append("Chuẩn đầu ra CLO: ").append(String.join("; ", request.getClos())).append("\n");
        }
        if (request.getUserPrompt() != null && !request.getUserPrompt().isBlank()) {
            sb.append("Yêu cầu định hướng từ giảng viên: ").append(request.getUserPrompt()).append("\n");
        }
        sb.append("\nDanh sách các sách tìm được trong thư viện trường:\n");
        for (RagMaterialRecommendResponse item : list) {
            sb.append(String.format("- ID: %d | Tiêu đề: %s | Tác giả: %s | Năm: %s\n",
                    item.getId(), item.getTitle(), item.getAuthor(), item.getPublishYear()));
        }

        String sys = """
            BẠN LÀ HỘI ĐỒNG THẨM ĐỊNH HỌC THUẬT.
            Hãy phân tích danh sách các sách trong thư viện trường và đối chiếu với chuẩn đầu ra môn học:
            1. Quyết định cuốn nào nên là 'main' (Giáo trình chính) và cuốn nào là 'reference' (Tham khảo).
            2. Viết lý do đánh giá học thuật cụ thể (relevanceReason): chỉ rõ sách hỗ trợ những CLO hoặc khối kiến thức nào.
            Trả về JSON đúng cấu trúc:
            {
              "evaluations": [
                {
                  "id": 123,
                  "suggestedRole": "main" hoặc "reference",
                  "relevanceReason": "Lý do học thuật đối chiếu..."
                }
              ]
            }
            """;

        String json = geminiAiService.generateSystemGeminiJson(sys, sb.toString(), request.getModelName());
        if (json == null || json.isBlank()) return;

        try {
            JsonNode root = objectMapper.readTree(json);
            JsonNode evals = root.has("evaluations") ? root.path("evaluations") : root;
            if (evals.isArray()) {
                Map<Long, JsonNode> map = new HashMap<>();
                for (JsonNode node : evals) {
                    if (node.has("id")) {
                        map.put(node.path("id").asLong(), node);
                    }
                }
                for (RagMaterialRecommendResponse r : list) {
                    if (map.containsKey(r.getId())) {
                        JsonNode e = map.get(r.getId());
                        if (e.has("suggestedRole")) r.setSuggestedRole(e.path("suggestedRole").asText());
                        if (e.has("relevanceReason")) r.setRelevanceReason(e.path("relevanceReason").asText());
                    }
                }
            }
        } catch (Exception ex) {
            log.warn("[RAG-ENRICH] Bóc tách JSON đánh giá thất bại: {}", ex.getMessage());
        }
    }

    @Transactional(readOnly = true)
    public List<RagMaterialRecommendResponse> searchMaterials(String query, int limit) {
        if (query == null || query.isBlank()) {
            return Collections.emptyList();
        }
        int effectiveLimit = limit > 0 ? limit : 10;
        long t0 = System.currentTimeMillis();
        String vectorString = geminiEmbeddingService.getEmbeddingVectorString(query, null);
        long t1 = System.currentTimeMillis();

        List<LibraryMaterialSearchResult> rawResults;
        if (vectorString != null && materialRepository.countWithEmbeddings() > 0) {
            rawResults = materialRepository.searchByVector(vectorString, effectiveLimit);
        } else {
            rawResults = materialRepository.searchByKeyword(query, effectiveLimit);
        }
        long t2 = System.currentTimeMillis();
        log.info("[RAG-METRICS] endpoint=search | embedMs={} | vectorMs={} | totalMs={} | hits={}",
                t1 - t0, t2 - t1, t2 - t0, rawResults.size());
        return rawResults.stream().map(r -> mapToResponse(r, null)).toList();
    }

    @Transactional
    public LibraryMaterial importBookDocument(JsonNode docNode) {
        String bookCode = docNode.path("id").asText(null);
        String title = docNode.path("title").asText("");
        if (title.isBlank()) {
            return null;
        }

        LibraryMaterial material = (bookCode != null)
                ? materialRepository.findByBookCodeAndDeletedFalse(bookCode).orElseGet(LibraryMaterial::new)
                : new LibraryMaterial();

        material.setBookCode(bookCode);
        material.setTitle(title);
        material.setAuthor(docNode.path("author").asText(null));
        material.setPublisher(docNode.path("publisher").asText(null));
        material.setPublishYear(docNode.path("year").asText(null));
        material.setShelfCode(docNode.path("shelf_code").asText(null));
        material.setDdcCode(docNode.path("ddc_code").asText(null));
        material.setMajor(docNode.path("major").asText(null));
        material.setSpecialization(docNode.path("specialization").asText(null));
        material.setLanguage(docNode.path("language").asText("vi"));
        material.setHasOnlineEnrichment(docNode.path("has_online_enrichment").asBoolean(false));
        material.setOnlineSource(docNode.path("online_source").asText(null));

        String contentToEmbed = docNode.path("content_to_embed").asText(null);
        if (contentToEmbed == null || contentToEmbed.isBlank()) {
            contentToEmbed = "Tên tài liệu: " + title + "\nTác giả: " + material.getAuthor();
        }
        material.setContentToEmbed(contentToEmbed);

        LibraryMaterial saved = materialRepository.save(material);

        // Compute and store embedding with Gemini System Key (768 dims)
        String vectorStr = geminiEmbeddingService.getEmbeddingVectorString(contentToEmbed, null);
        if (vectorStr != null && !vectorStr.isBlank()) {
            materialRepository.updateEmbedding(saved.getId(), vectorStr);
        }

        return saved;
    }

    @Transactional
    public Map<String, Object> batchEmbedPendingMaterials(int limit, String apiKeyOverride) {
        int effectiveLimit = limit > 0 ? limit : 500;
        List<LibraryMaterial> pendingList = materialRepository.findPendingEmbeddingMaterials(effectiveLimit);
        if (pendingList.isEmpty()) {
            return Map.of("totalFound", 0, "successCount", 0, "failedCount", 0, "remainingPending", 0L);
        }

        int batchSize = 10;
        int successCount = 0;
        int failedCount = 0;

        for (int i = 0; i < pendingList.size(); i += batchSize) {
            int end = Math.min(i + batchSize, pendingList.size());
            List<LibraryMaterial> chunk = pendingList.subList(i, end);
            List<String> texts = chunk.stream().map(m -> {
                String t = m.getContentToEmbed();
                return (t != null && !t.isBlank()) ? t : ("Tên tài liệu: " + m.getTitle() + "\nTác giả: " + m.getAuthor());
            }).toList();

            List<List<Double>> vectors = geminiEmbeddingService.getBatchEmbeddingVectors(texts, apiKeyOverride);
            if (vectors != null && vectors.size() == chunk.size()) {
                for (int j = 0; j < chunk.size(); j++) {
                    String vectorStr = GeminiEmbeddingService.formatAsPgVector(vectors.get(j));
                    materialRepository.updateEmbedding(chunk.get(j).getId(), vectorStr);
                    successCount++;
                }
            } else {
                for (LibraryMaterial mat : chunk) {
                    String t = mat.getContentToEmbed();
                    String clean = (t != null && !t.isBlank()) ? t : ("Tên tài liệu: " + mat.getTitle() + "\nTác giả: " + mat.getAuthor());
                    String vStr = geminiEmbeddingService.getEmbeddingVectorString(clean, apiKeyOverride);
                    if (vStr != null && !vStr.isBlank()) {
                        materialRepository.updateEmbedding(mat.getId(), vStr);
                        successCount++;
                    } else {
                        failedCount++;
                    }
                }
            }

            try { Thread.sleep(1500); } catch (InterruptedException ignored) {}
        }

        long remaining = materialRepository.countPendingEmbeddings();
        log.info("[GEMINI-BATCH] Đã xử lý {} cuốn (Thành công: {}, Thất bại: {}, Còn lại: {})",
                pendingList.size(), successCount, failedCount, remaining);

        return Map.of(
                "totalFound", pendingList.size(),
                "successCount", successCount,
                "failedCount", failedCount,
                "remainingPending", remaining
        );
    }

    private String buildQueryText(RagMaterialRecommendRequest request) {
        StringBuilder sb = new StringBuilder();
        if (request.getCourseName() != null && !request.getCourseName().isBlank()) {
            sb.append("Môn học: ").append(request.getCourseName()).append(". ");
        }
        if (request.getCourseDescription() != null && !request.getCourseDescription().isBlank()) {
            sb.append("Mô tả nội dung: ").append(request.getCourseDescription()).append(". ");
        }
        if (request.getClos() != null && !request.getClos().isEmpty()) {
            sb.append("Mục tiêu và chuẩn đầu ra CLO: ").append(String.join("; ", request.getClos())).append(". ");
        }
        if (request.getUserPrompt() != null && !request.getUserPrompt().isBlank()) {
            sb.append("Định hướng học liệu: ").append(request.getUserPrompt());
        }
        return sb.toString().trim();
    }

    private RagMaterialRecommendResponse mapToResponse(LibraryMaterialSearchResult r, RagMaterialRecommendRequest req) {
        String title = r.getTitle() != null ? r.getTitle() : "";
        String titleLower = title.toLowerCase();

        String suggestedRole = (titleLower.contains("giáo trình") || titleLower.contains("textbook")
                || (r.getSimilarityScore() != null && r.getSimilarityScore() >= 0.82))
                ? "main" : "reference";

        String reason;
        if (r.getSimilarityScore() != null && r.getSimilarityScore() > 0.0) {
            reason = String.format("Độ tương thích ngữ nghĩa: %.1f%% với nội dung và chuẩn đầu ra môn học", r.getSimilarityScore() * 100);
        } else {
            reason = "Phù hợp theo từ khóa và chuyên ngành học thuật";
        }

        List<String> subjectsList = new ArrayList<>();
        if (r.getSubjects() != null && !r.getSubjects().isBlank()) {
            try {
                subjectsList = objectMapper.readValue(r.getSubjects(), new TypeReference<List<String>>() {});
            } catch (Exception ignored) {}
        }

        String location = "Mã giá: " + (r.getShelfCode() != null ? r.getShelfCode() : "N/A")
                + (r.getDdcCode() != null ? " (Phân loại DDC: " + r.getDdcCode() + ")" : "");

        return RagMaterialRecommendResponse.builder()
                .id(r.getId())
                .bookCode(r.getBookCode())
                .title(r.getTitle())
                .author(r.getAuthor())
                .publisher(r.getPublisher())
                .publishYear(r.getPublishYear())
                .shelfCode(r.getShelfCode())
                .ddcCode(r.getDdcCode())
                .description(r.getDescription())
                .subjects(subjectsList)
                .suggestedRole(suggestedRole)
                .similarityScore(r.getSimilarityScore())
                .relevanceReason(reason)
                .libraryLocation(location)
                .build();
    }
}
