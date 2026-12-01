package com.euni.backend.controller;

import com.euni.backend.dto.request.SurveyCampaignRequest;
import com.euni.backend.dto.SurveyCampaignDto;
import com.euni.backend.dto.SurveyCampaignStepDto;
import com.euni.backend.dto.response.ApiResponse;
import com.euni.backend.service.SurveyCampaignService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/survey/campaigns")
@RequiredArgsConstructor
@CrossOrigin(origins = "*", maxAge = 3600)
public class SurveyCampaignController extends BaseController {

    private final SurveyCampaignService campaignService;

    @GetMapping
    public ResponseEntity<ApiResponse<List<SurveyCampaignDto>>> getAll() {
        return ok(campaignService.getAll());
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<SurveyCampaignDto>> getById(@PathVariable Long id) {
        return ok(campaignService.getById(id));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'DTDH', 'DEAN')")
    public ResponseEntity<ApiResponse<SurveyCampaignDto>> create(@RequestBody SurveyCampaignRequest request) {
        return ok("Tạo đợt khảo sát thành công", campaignService.create(request));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'DTDH', 'DEAN')")
    public ResponseEntity<ApiResponse<SurveyCampaignDto>> update(@PathVariable Long id, @RequestBody SurveyCampaignRequest request) {
        return ok("Cập nhật đợt khảo sát thành công", campaignService.update(id, request));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'DTDH', 'DEAN')")
    public ResponseEntity<ApiResponse<Void>> delete(@PathVariable Long id) {
        campaignService.delete(id);
        return ok("Đã hủy đợt khảo sát thành công", null);
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAnyRole('ADMIN', 'DTDH', 'DEAN')")
    public ResponseEntity<ApiResponse<SurveyCampaignDto>> cancel(@PathVariable Long id) {
        return ok("Đã hủy đợt khảo sát thành công", campaignService.cancelCampaign(id));
    }

    @GetMapping("/check-code")
    public ResponseEntity<ApiResponse<Boolean>> checkCode(@RequestParam String code) {
        return ok(campaignService.checkCode(code));
    }

    @PostMapping("/{id}/steps/{stepId}/save")
    public ResponseEntity<ApiResponse<SurveyCampaignStepDto>> saveStepData(
            @PathVariable Long id,
            @PathVariable Long stepId,
            @RequestBody Map<String, Object> data) {
        String resultData = data.get("resultData") != null ? data.get("resultData").toString() : "{}";
        String status = data.get("status") != null ? data.get("status").toString() : null;
        String reviewNote = data.get("reviewNote") != null ? data.get("reviewNote").toString() : null;
        return ok(campaignService.saveStepData(id, stepId, resultData, status, reviewNote));
    }

    @GetMapping("/{id}/courses/{courseId}")
    public ResponseEntity<ApiResponse<com.euni.backend.dto.SurveyCampaignCourseDetailDto>> getCampaignCourseDetail(
            @PathVariable Long id,
            @PathVariable Long courseId,
            @RequestParam(required = false) Long stepId) {
        return ok(campaignService.getCampaignCourseDetail(id, courseId, stepId));
    }

    @PostMapping("/{id}/courses/{courseId}/save")
    public ResponseEntity<ApiResponse<com.euni.backend.dto.SurveyCampaignCourseDetailDto>> saveCampaignCourseDetail(
            @PathVariable Long id,
            @PathVariable Long courseId,
            @RequestBody Map<String, Object> data) {
        return ok("Lưu đề cương học phần thành công", campaignService.saveCampaignCourseDetail(id, courseId, data));
    }

    @PostMapping("/{id}/approve")
    @PreAuthorize("hasAnyRole('ADMIN', 'DEAN', 'COUNCIL')")
    public ResponseEntity<ApiResponse<Void>> approveCampaign(@PathVariable Long id) {
        campaignService.approveCampaign(id);
        return ok("Phê duyệt đợt khảo sát và đồng bộ dữ liệu thành công", null);
    }
}
