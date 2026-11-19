package com.euni.backend.controller;

import com.euni.backend.dto.request.RagMaterialRecommendRequest;
import com.euni.backend.dto.response.RagMaterialRecommendResponse;
import com.euni.backend.service.LibraryMaterialRagService;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.List;

@Slf4j
@RestController
@RequestMapping("/api/v1/rag/materials")
@RequiredArgsConstructor
@CrossOrigin(origins = "*", maxAge = 3600)
public class LibraryMaterialRagController {

    private final LibraryMaterialRagService ragService;

    @PostMapping("/recommend")
    public ResponseEntity<List<RagMaterialRecommendResponse>> recommendMaterials(
            @RequestBody RagMaterialRecommendRequest request,
            Principal principal
    ) {
        String username = principal != null ? principal.getName() : null;
        log.info("[RAG-API] Nhận yêu cầu gợi ý học liệu cho môn: {}, user: {}", request.getCourseName(), username);
        List<RagMaterialRecommendResponse> response = ragService.recommendMaterials(request);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/search")
    public ResponseEntity<List<RagMaterialRecommendResponse>> searchMaterials(
            @RequestParam(name = "query") String query,
            @RequestParam(name = "limit", defaultValue = "10") int limit
    ) {
        List<RagMaterialRecommendResponse> results = ragService.searchMaterials(query, limit);
        return ResponseEntity.ok(results);
    }

    @PostMapping("/bulk-import")
    public ResponseEntity<?> bulkImport(@RequestBody List<JsonNode> documents) {
        int imported = 0;
        for (JsonNode doc : documents) {
            try {
                if (ragService.importBookDocument(doc) != null) {
                    imported++;
                }
            } catch (Exception e) {
                log.warn("[RAG-IMPORT] Lỗi import sách {}: {}", doc.path("title").asText(), e.getMessage());
            }
        }
        return ResponseEntity.ok("Import thành công " + imported + "/" + documents.size() + " tài liệu học liệu.");
    }

    @PostMapping("/batch-embed")
    public ResponseEntity<?> batchEmbed(
            @RequestParam(name = "limit", defaultValue = "500") int limit,
            @RequestParam(name = "apiKey", required = false) String apiKey,
            Principal principal
    ) {
        String username = principal != null ? principal.getName() : null;
        log.info("[RAG-API] Nhận lệnh chạy batch embedding bằng Gemini cho tối đa {} tài liệu. User: {}", limit, username);
        java.util.Map<String, Object> result = ragService.batchEmbedPendingMaterials(limit, apiKey);
        return ResponseEntity.ok(result);
    }
}
