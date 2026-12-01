package com.euni.backend.service;

import com.euni.backend.entity.SurveyCampaign;
import com.euni.backend.entity.SurveyCampaignStep;
import com.euni.backend.entity.SurveyForm;
import com.euni.backend.entity.enums.SurveyCampaignStatus;
import com.euni.backend.entity.enums.SurveyFormStatus;
import com.euni.backend.repository.SurveyCampaignStepRepository;
import com.euni.backend.repository.SurveyFormRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.util.*;

@Service
@RequiredArgsConstructor
public class WorkflowStepGuardService {

    private final SurveyCampaignStepRepository stepRepository;
    private final SurveyFormRepository formRepository;
    private final ObjectMapper objectMapper;

    public void validateStepSaveTransition(SurveyCampaignStep step, String resultData, String targetStatus, String reviewNote) {
        assertCampaignWritable(step.getCampaign());
        assertPrerequisitesCompleted(step);

        JsonNode config = parseJsonObject(step.getConfiguration());
        String screenCode = textOrNull(config, "screenCode");
        String currentStatus = normalizeStatus(step.getStatus());
        String newStatus = normalizeStatus(targetStatus != null && !targetStatus.isBlank() ? targetStatus : "COMPLETED");

        boolean isApproverTransition = "COMPLETED".equals(newStatus) || "REJECTED".equals(newStatus)
                || ("COMPLETED".equals(currentStatus) && !"COMPLETED".equals(newStatus));

        if (isApproverTransition) {
            validateApproverTransition(step, config, screenCode, currentStatus, newStatus, reviewNote);
            return;
        }
        validateMakerTransition(config, screenCode, currentStatus, newStatus, resultData);
    }

    public void validateCourseDetailSave(SurveyCampaignStep step, String targetStatus) {
        if (step == null) {
            throw new IllegalStateException("Không tìm thấy bước xây dựng đề cương học phần trong đợt khảo sát.");
        }
        assertCampaignWritable(step.getCampaign());
        assertPrerequisitesCompleted(step);

        JsonNode config = parseJsonObject(step.getConfiguration());
        assertHasAnyRole(extractRoles(config, true), "Bạn không được phân công quyền thực hiện bước đề cương học phần.");

        String currentStatus = normalizeStatus(step.getStatus());
        if ("UNDER_REVIEW".equals(currentStatus) || "COMPLETED".equals(currentStatus)) {
            throw new IllegalStateException("Bước đề cương đang ở trạng thái " + currentStatus + ", không thể chỉnh sửa trực tiếp.");
        }
    }

    public void validateFormAction(SurveyCampaignStep step, boolean approverAction, String rejectReason, boolean requireReason) {
        assertCampaignWritable(step.getCampaign());
        assertPrerequisitesCompleted(step);

        JsonNode config = parseJsonObject(step.getConfiguration());
        Set<String> allowed = extractRoles(config, !approverAction);
        String msg = approverAction
                ? "Bạn không có quyền phê duyệt thiết kế biểu mẫu khảo sát."
                : "Bạn không được phân công quyền soạn thảo biểu mẫu khảo sát.";
        assertHasAnyRole(allowed, msg);

        if (requireReason && (rejectReason == null || rejectReason.isBlank())) {
            throw new IllegalArgumentException("Vui lòng nhập lý do yêu cầu chỉnh sửa biểu mẫu.");
        }
    }

    public void assertCampaignWritable(SurveyCampaign campaign) {
        if (campaign == null) return;
        SurveyCampaignStatus st = campaign.getStatus();
        if (st == SurveyCampaignStatus.APPROVED || st == SurveyCampaignStatus.CANCELLED) {
            throw new IllegalStateException("Đợt khảo sát đã ở trạng thái " + st + ", không thể chỉnh sửa bước.");
        }
    }

    public void assertPrerequisitesCompleted(SurveyCampaignStep step) {
        JsonNode config = parseJsonObject(step.getConfiguration());
        List<String> prereqCodes = extractPrerequisiteCodes(config);
        if (prereqCodes.isEmpty() || step.getCampaign() == null) return;

        List<SurveyCampaignStep> allSteps = stepRepository.findByCampaignIdOrderByStepIndexAsc(step.getCampaign().getId());
        List<String> missing = new ArrayList<>();
        for (String code : prereqCodes) {
            if (!isStepCodeCompleted(allSteps, code)) {
                missing.add(code);
            }
        }
        if (!missing.isEmpty()) {
            throw new IllegalStateException("Bước đang bị khóa (LOCKED): cần hoàn thành bước tiền đề " + String.join(", ", missing) + " trước.");
        }
    }

    private void validateApproverTransition(SurveyCampaignStep step, JsonNode config, String screenCode,
                                            String currentStatus, String newStatus, String reviewNote) {
        assertHasAnyRole(extractRoles(config, false), "Bạn không có quyền phê duyệt hoặc từ chối bước công việc này.");

        if ("REJECTED".equals(newStatus)) {
            if (!"UNDER_REVIEW".equals(currentStatus)) {
                throw new IllegalStateException("Chỉ được yêu cầu chỉnh sửa khi bước đang ở trạng thái UNDER_REVIEW.");
            }
            if (reviewNote == null || reviewNote.isBlank()) {
                throw new IllegalArgumentException("Vui lòng nhập lý do yêu cầu chỉnh sửa trước khi từ chối.");
            }
            return;
        }
        if ("COMPLETED".equals(newStatus)) {
            validateCompleteGate(step, screenCode, currentStatus);
        }
    }

    private void validateCompleteGate(SurveyCampaignStep step, String screenCode, String currentStatus) {
        if ("S1_KHAO_SAT_NHU_CAU".equals(screenCode)) {
            SurveyForm form = formRepository.findByCampaignStepIdAndIsCurrentTrueAndDeletedFalse(step.getId()).orElse(null);
            boolean validS1 = "UNDER_REVIEW".equals(currentStatus) || (form != null && (form.getStatus() == SurveyFormStatus.PUBLISHED || form.getStatus() == SurveyFormStatus.CLOSED));
            if (!validS1) {
                throw new IllegalStateException("Bước khảo sát cần được xuất bản hoặc nộp duyệt trước khi hoàn thành.");
            }
            return;
        }
        if (!"UNDER_REVIEW".equals(currentStatus) && !"COMPLETED".equals(currentStatus)) {
            throw new IllegalStateException("Bước phải ở trạng thái UNDER_REVIEW trước khi phê duyệt COMPLETED.");
        }
    }

    private void validateMakerTransition(JsonNode config, String screenCode, String currentStatus, String newStatus, String resultData) {
        assertHasAnyRole(extractRoles(config, true), "Bạn không được phân công quyền thực hiện bước công việc này.");

        if ("UNDER_REVIEW".equals(currentStatus) && !"IN_PROGRESS".equals(newStatus)) {
            throw new IllegalStateException("Bước đang chờ duyệt (UNDER_REVIEW). Vui lòng thu hồi về IN_PROGRESS trước khi chỉnh sửa.");
        }
        if ("UNDER_REVIEW".equals(newStatus)) {
            validateRequiredStepData(screenCode, resultData);
        }
    }

    private void validateRequiredStepData(String screenCode, String resultData) {
        if (resultData == null || resultData.isBlank() || "{}".equals(resultData.trim()) || "[]".equals(resultData.trim())) {
            throw new IllegalArgumentException("Dữ liệu bước không được để trống khi nộp phê duyệt.");
        }
        JsonNode root = parseJsonStrict(resultData);
        if ("S2_PLO".equals(screenCode)) {
            validateS2Data(root);
        } else if ("S5_CLO".equals(screenCode)) {
            validateS5Data(root);
        } else if ("S6_MATRIX".equals(screenCode)) {
            validateS6Data(root);
        } else if (root.isObject() && root.isEmpty()) {
            throw new IllegalArgumentException("Vui lòng nhập đầy đủ dữ liệu trước khi nộp phê duyệt.");
        }
    }

    private void validateS2Data(JsonNode root) {
        JsonNode src = root.has("ploBuilder") && root.get("ploBuilder").isObject() ? root.get("ploBuilder") : root;
        JsonNode pos = src.has("pos") ? src.get("pos") : src.get("peos");
        JsonNode plos = src.get("plos");
        if (pos == null || !pos.isArray() || pos.isEmpty() || !allItemsHaveContent(pos)) {
            throw new IllegalArgumentException("Bước 2 yêu cầu tối thiểu 1 mục tiêu PO có nội dung hợp lệ.");
        }
        if (plos == null || !plos.isArray() || plos.isEmpty()) {
            throw new IllegalArgumentException("Bước 2 yêu cầu tối thiểu 1 chuẩn đầu ra PLO.");
        }
        for (JsonNode plo : plos) {
            if (plo.path("content").asText("").isBlank()) {
                throw new IllegalArgumentException("Nội dung chuẩn đầu ra PLO không được để trống.");
            }
            JsonNode pis = plo.get("pis");
            if (pis == null || !pis.isArray() || pis.isEmpty() || !allItemsHaveContent(pis)) {
                throw new IllegalArgumentException("Mỗi PLO phải có ít nhất 1 chỉ số thực hiện PI có nội dung.");
            }
        }
    }

    private void validateS5Data(JsonNode root) {
        if (!root.isObject() || root.isEmpty()) {
            throw new IllegalArgumentException("Bước 5 yêu cầu dữ liệu đề cương học phần trước khi nộp duyệt.");
        }
    }

    private void validateS6Data(JsonNode root) {
        JsonNode mapping = root.has("mapping") ? root.get("mapping") : root.get("matrix");
        if (mapping == null || !mapping.isObject() || mapping.isEmpty()) {
            throw new IllegalArgumentException("Bước 6 yêu cầu dữ liệu ma trận liên kết trước khi nộp duyệt.");
        }
    }

    private boolean allItemsHaveContent(JsonNode arrayNode) {
        for (JsonNode item : arrayNode) {
            if (item.path("content").asText("").isBlank()) return false;
        }
        return true;
    }

    private void assertHasAnyRole(Set<String> allowedRoles, String message) {
        Set<String> userRoles = getCurrentUserRoles();
        if (userRoles.contains("ADMIN")) return;
        if (allowedRoles.isEmpty()) {
            throw new AccessDeniedException(message);
        }
        for (String role : allowedRoles) {
            if (userRoles.contains(role)) return;
        }
        throw new AccessDeniedException(message);
    }

    private Set<String> getCurrentUserRoles() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) {
            throw new AccessDeniedException("Phiên đăng nhập không hợp lệ.");
        }
        Set<String> roles = new HashSet<>();
        for (GrantedAuthority authority : auth.getAuthorities()) {
            String code = authority.getAuthority().replaceFirst("^ROLE_", "").toUpperCase();
            roles.add(code);
        }
        return roles;
    }

    private Set<String> extractRoles(JsonNode config, boolean performer) {
        Set<String> roles = new HashSet<>();
        String pluralKey = performer ? "performerRoles" : "approverRoles";
        String altPluralKey = performer ? "executorRoles" : "approverRoles";
        String singularKey = performer ? "performerRole" : "approverRole";
        String altSingularKey = performer ? "executorRole" : "approverRole";

        addRolesFromNode(config.get(pluralKey), roles);
        addRolesFromNode(config.get(altPluralKey), roles);
        addRoleText(config.get(singularKey), roles);
        addRoleText(config.get(altSingularKey), roles);
        return roles;
    }

    private void addRolesFromNode(JsonNode arr, Set<String> out) {
        if (arr == null || !arr.isArray()) return;
        for (JsonNode n : arr) {
            addRoleText(n, out);
        }
    }

    private void addRoleText(JsonNode node, Set<String> out) {
        if (node == null || node.isNull()) return;
        String val = node.asText("").trim().toUpperCase();
        if (!val.isEmpty()) out.add(val);
    }

    private List<String> extractPrerequisiteCodes(JsonNode config) {
        List<String> codes = new ArrayList<>();
        JsonNode arr = config.get("prerequisiteStepCodes");
        if (arr != null && arr.isArray()) {
            for (JsonNode item : arr) {
                String c = item.asText("").trim();
                if (!c.isEmpty()) codes.add(c);
            }
        }
        if (codes.isEmpty()) {
            String single = textOrNull(config, "prerequisiteStepCode");
            if (single != null && !single.isBlank()) codes.add(single.trim());
        }
        return codes;
    }

    private boolean isStepCodeCompleted(List<SurveyCampaignStep> steps, String targetCode) {
        for (SurveyCampaignStep s : steps) {
            JsonNode cfg = parseJsonObject(s.getConfiguration());
            String sc = textOrNull(cfg, "screenCode");
            String stCode = textOrNull(cfg, "stepCode");
            if (targetCode.equalsIgnoreCase(sc) || targetCode.equalsIgnoreCase(stCode)) {
                return "COMPLETED".equalsIgnoreCase(s.getStatus());
            }
        }
        return true;
    }

    private JsonNode parseJsonObject(String json) {
        if (json == null || json.isBlank()) return objectMapper.createObjectNode();
        try {
            JsonNode n = objectMapper.readTree(json);
            return n.isObject() ? n : objectMapper.createObjectNode();
        } catch (Exception e) {
            return objectMapper.createObjectNode();
        }
    }

    private JsonNode parseJsonStrict(String json) {
        try {
            return objectMapper.readTree(json);
        } catch (Exception e) {
            throw new IllegalArgumentException("Dữ liệu bước phải là JSON hợp lệ.");
        }
    }

    private String textOrNull(JsonNode node, String field) {
        return node != null && node.has(field) && !node.get(field).isNull() ? node.get(field).asText() : null;
    }

    private String normalizeStatus(String status) {
        return status == null ? "DRAFT" : status.trim().toUpperCase();
    }
}
