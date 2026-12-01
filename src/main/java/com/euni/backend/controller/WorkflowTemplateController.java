package com.euni.backend.controller;

import com.euni.backend.dto.request.WorkflowTemplateRequest;
import com.euni.backend.dto.response.ApiResponse;
import com.euni.backend.dto.response.WorkflowDraftResponse;
import com.euni.backend.dto.response.WorkflowTemplateResponse;
import com.euni.backend.entity.enums.WorkflowStatus;
import com.euni.backend.service.WorkflowTemplateService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/workflow-templates")
@RequiredArgsConstructor
@CrossOrigin(origins = "*", maxAge = 3600)
public class WorkflowTemplateController extends BaseController {
    private final WorkflowTemplateService templateService;

    @GetMapping
    public ResponseEntity<ApiResponse<List<WorkflowTemplateResponse>>> getAll() {
        return ok(templateService.getAllLatestTemplates());
    }

    @GetMapping("/check-code")
    public ResponseEntity<ApiResponse<Boolean>> checkCode(
            @RequestParam String code,
            @RequestParam(required = false) Long currentId) {
        return ok(templateService.checkCodeExists(code, currentId));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<WorkflowTemplateResponse>> getById(@PathVariable Long id) {
        return ok(templateService.getTemplateById(id));
    }

    @GetMapping("/{id}/history")
    public ResponseEntity<ApiResponse<List<WorkflowTemplateResponse>>> getHistory(@PathVariable Long id) {
        return ok(templateService.getHistoryByTemplateId(id));
    }

    @PostMapping("/save-official")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<WorkflowTemplateResponse>> saveOfficial(@RequestBody WorkflowTemplateRequest request) {
        return ok(templateService.saveOfficialTemplate(request));
    }

    @PostMapping("/sync-draft")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<WorkflowDraftResponse>> syncDraft(@RequestBody WorkflowTemplateRequest request) {
        return ok(templateService.syncDraft(request));
    }

    @GetMapping("/draft/{code}")
    public ResponseEntity<ApiResponse<WorkflowDraftResponse>> getDraft(@PathVariable String code) {
        return templateService.getDraftByCode(code)
                .map(this::ok)
                .orElse(ok(null));
    }

    @GetMapping("/latest/{code}")
    public ResponseEntity<ApiResponse<WorkflowTemplateResponse>> getLatestByCode(@PathVariable String code) {
        return templateService.getLatestTemplateByCode(code)
                .map(this::ok)
                .orElse(ok(null));
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<WorkflowTemplateResponse>> updateStatus(
            @PathVariable Long id,
            @RequestBody Map<String, String> body) {
        WorkflowStatus status = WorkflowStatus.valueOf(body.get("status").toUpperCase());
        return ok(templateService.updateStatus(id, status));
    }
}
