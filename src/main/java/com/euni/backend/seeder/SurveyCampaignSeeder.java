package com.euni.backend.seeder;

import com.euni.backend.entity.Program;
import com.euni.backend.entity.SurveyCampaign;
import com.euni.backend.entity.SurveyCampaignStep;
import com.euni.backend.entity.WorkflowTemplate;
import com.euni.backend.entity.enums.SurveyCampaignStatus;
import com.euni.backend.entity.ProgramCourse;
import com.euni.backend.entity.Syllabus;
import com.euni.backend.repository.ProgramCourseRepository;
import com.euni.backend.repository.ProgramRepository;
import com.euni.backend.repository.SurveyCampaignRepository;
import com.euni.backend.repository.SyllabusRepository;
import com.euni.backend.repository.WorkflowTemplateRepository;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;

@Component
@RequiredArgsConstructor
@Slf4j
@Order(4)
@ConditionalOnProperty(name = "app.seeder.survey-campaign.enabled", havingValue = "true", matchIfMissing = true)
public class SurveyCampaignSeeder implements CommandLineRunner {

    private final SurveyCampaignRepository surveyCampaignRepository;
    private final ProgramRepository programRepository;
    private final WorkflowTemplateRepository workflowTemplateRepository;
    private final ProgramCourseRepository programCourseRepository;
    private final SyllabusRepository syllabusRepository;
    private final ObjectMapper objectMapper;

    @Override
    @Transactional
    public void run(String... args) throws Exception {
        log.info("Starting safe Survey Campaign seeding (natural key existence checks)...");

        // 1. Get programs and workflow templates
        Optional<Program> seProgOpt = programRepository.findByCode("CTDT-SE-CLC-2026");
        Optional<Program> csProgOpt = programRepository.findByCode("CTDT-CS-CLC-2025");
        Optional<Program> isProgOpt = programRepository.findByCode("CTDT-IS-2025");
        Optional<WorkflowTemplate> wfOpt = workflowTemplateRepository.findTopByCodeAndDeletedFalseOrderByVersionDesc("WF_SURVEY_STANDARD_6STEP");

        if (seProgOpt.isEmpty() || wfOpt.isEmpty()) {
            log.warn("Required Program or WorkflowTemplate not found, skipping campaign seeding.");
            return;
        }

        Program seProg = seProgOpt.get();
        WorkflowTemplate wf = wfOpt.get();

        // 2. Seed Campaign 1: Active SE Campaign with realistic steps & step execution data
        seedActiveSeCampaign(seProg, wf);

        // 3. Seed Campaign 2: Approved CS Campaign
        if (csProgOpt.isPresent()) {
            seedCompletedCsCampaign(csProgOpt.get(), wf);
        }

        // 4. Seed Campaign 3: Cancelled IS Campaign
        if (isProgOpt.isPresent()) {
            seedCancelledIsCampaign(isProgOpt.get(), wf);
        }

        log.info("Survey Campaign seeding completed successfully.");
    }

    private void seedActiveSeCampaign(Program program, WorkflowTemplate wfTemplate) {
        String code = "CAM-SE-CLC-2026";
        SurveyCampaign existingCampaign = surveyCampaignRepository.findByCode(code).orElse(null);
        if (existingCampaign != null) {
            boolean updated = false;
            for (SurveyCampaignStep s : existingCampaign.getSteps()) {
                if (s.getStepIndex() == 1 && !"COMPLETED".equals(s.getStatus())) {
                    s.setStatus("COMPLETED");
                    updated = true;
                }
                if (s.getStepIndex() == 2 && (s.getResultData() == null || s.getResultData().trim().isEmpty() || "{}".equals(s.getResultData().trim()))) {
                    s.setResultData(createS2SampleResultData());
                    s.setStatus("IN_PROGRESS");
                    updated = true;
                }
            }
            if (updated) {
                surveyCampaignRepository.save(existingCampaign);
                log.info("Updated existing campaign {} with S2 PLO seed data", code);
            }
            return;
        }

        try {
            SurveyCampaign campaign = SurveyCampaign.builder()
                    .name("Đợt Khảo sát & Cập nhật CTĐT Kỹ thuật Phần mềm CLC 2026")
                    .code(code)
                    .description("Đợt khảo sát toàn diện rà soát chuẩn đầu ra PLO, xây dựng Đề cương CLO và Ma trận kỹ năng cho khóa 2026.")
                    .program(program)
                    .workflowTemplate(wfTemplate)
                    .status(SurveyCampaignStatus.IN_PROGRESS)
                    .startDate(LocalDateTime.now().minusDays(5))
                    .endDate(LocalDateTime.now().plusDays(25))
                    .build();

            List<SurveyCampaignStep> steps = buildStepsFromTemplate(campaign, wfTemplate);
            campaign.setSteps(steps);
            SurveyCampaign saved = surveyCampaignRepository.save(campaign);
            seedCampaignCourses(saved, program);
        } catch (Exception e) {
            log.error("Failed to seed campaign {}", code, e);
        }
    }

    private void seedCompletedCsCampaign(Program program, WorkflowTemplate wfTemplate) {
        String code = "CAM-CS-CLC-2025";
        surveyCampaignRepository.findByCode(code).orElseGet(() -> {
            try {
                SurveyCampaign campaign = SurveyCampaign.builder()
                        .name("Đợt Khảo sát Đánh giá định kỳ CTĐT Khoa học Máy tính 2025")
                        .code(code)
                        .description("Đợt khảo sát hoàn thành và đã phê duyệt đồng bộ Master Data năm 2025.")
                        .program(program)
                        .workflowTemplate(wfTemplate)
                        .status(SurveyCampaignStatus.APPROVED)
                        .startDate(LocalDateTime.now().minusMonths(6))
                        .endDate(LocalDateTime.now().minusMonths(5))
                        .build();

                List<SurveyCampaignStep> steps = buildStepsFromTemplate(campaign, wfTemplate);
                steps.forEach(s -> s.setStatus("COMPLETED"));
                campaign.setSteps(steps);
                SurveyCampaign saved = surveyCampaignRepository.save(campaign);
                seedCampaignCourses(saved, program);
                return saved;
            } catch (Exception e) {
                log.error("Failed to seed campaign {}", code, e);
                return null;
            }
        });
    }

    private void seedCancelledIsCampaign(Program program, WorkflowTemplate wfTemplate) {
        String code = "CAM-IS-2025-CANCELLED";
        surveyCampaignRepository.findByCode(code).orElseGet(() -> {
            try {
                SurveyCampaign campaign = SurveyCampaign.builder()
                        .name("Đợt Khảo sát CTĐT Hệ thống Thông tin 2025 (Đã Hủy)")
                        .code(code)
                        .description("Đợt khảo sát đã hủy bỏ để khởi tạo đợt quy chuẩn mới.")
                        .program(program)
                        .workflowTemplate(wfTemplate)
                        .status(SurveyCampaignStatus.CANCELLED)
                        .startDate(LocalDateTime.now().minusMonths(3))
                        .endDate(LocalDateTime.now().minusMonths(2))
                        .build();

                List<SurveyCampaignStep> steps = buildStepsFromTemplate(campaign, wfTemplate);
                campaign.setSteps(steps);
                SurveyCampaign saved = surveyCampaignRepository.save(campaign);
                seedCampaignCourses(saved, program);
                return saved;
            } catch (Exception e) {
                log.error("Failed to seed campaign {}", code, e);
                return null;
            }
        });
    }

    private void seedCampaignCourses(SurveyCampaign campaign, Program program) {
        try {
            List<ProgramCourse> pcs = programCourseRepository.findAllByProgramId(program.getId());
            for (ProgramCourse pc : pcs) {
                if (syllabusRepository.findByProgramCourseIdAndDeletedFalse(pc.getId()).isEmpty()) {
                    Syllabus s = Syllabus.builder()
                            .programCourse(pc)
                            .version("1.0")
                            .status(campaign.getStatus() == SurveyCampaignStatus.APPROVED ? "APPROVED" : "DRAFT")
                            .teachingMethods("Thuyết giảng kết hợp thảo luận nhóm và thực hành đồ án.")
                            .studentDuties("Tham dự tối thiểu 80% số tiết trên lớp, hoàn thành bài tập lớn.")
                            .isMaster(true)
                            .build();
                    syllabusRepository.save(s);
                }
            }
        } catch (Exception e) {
            log.error("Failed to seed syllabuses for campaign {}", campaign.getCode(), e);
        }
    }

    @SuppressWarnings("unchecked")
    private List<SurveyCampaignStep> buildStepsFromTemplate(SurveyCampaign campaign, WorkflowTemplate wfTemplate) {
        List<SurveyCampaignStep> steps = new ArrayList<>();
        try {
            Map<String, Object> jsonMap = objectMapper.readValue(wfTemplate.getJsonContent(), new TypeReference<>() {});
            List<Map<String, Object>> templateSteps = (List<Map<String, Object>>) jsonMap.get("steps");
            if (templateSteps == null) return steps;

            for (Map<String, Object> tStep : templateSteps) {
                String name = (String) tStep.get("name");
                String stepCode = (String) tStep.get("code");
                String screenCode = (String) tStep.get("screenCode");
                String masterStepId = (String) tStep.get("masterStepId");
                Integer orderNo = (Integer) tStep.get("orderNo");
                List<String> prereqs = (List<String>) tStep.get("prerequisiteStepCodes");

                Map<String, Object> config = new HashMap<>();
                config.put("screenCode", screenCode != null ? screenCode : stepCode);
                config.put("stepCode", stepCode);
                config.put("masterStepId", masterStepId);
                config.put("performerRole", tStep.get("executorRole"));
                config.put("approverRole", tStep.get("approverRole"));
                config.put("prerequisiteStepCodes", prereqs != null ? prereqs : List.of());

                String status = "PENDING";
                if (orderNo != null && orderNo == 1) {
                    status = "COMPLETED";
                } else if (orderNo != null && orderNo == 2) {
                    status = "IN_PROGRESS";
                }

                String resultData = null;
                if (orderNo != null && orderNo == 2) {
                    resultData = createS2SampleResultData();
                }

                SurveyCampaignStep step = SurveyCampaignStep.builder()
                        .campaign(campaign)
                        .stepIndex(orderNo != null ? orderNo : 1)
                        .stepName(name)
                        .status(status)
                        .configuration(objectMapper.writeValueAsString(config))
                        .resultData(resultData)
                        .requiredDocuments(objectMapper.writeValueAsString(List.of("Tờ trình", "Hồ sơ đính kèm")))
                        .deadline(LocalDateTime.now().plusDays(10L * (orderNo != null ? orderNo : 1)))
                        .build();

                steps.add(step);
            }
        } catch (Exception e) {
            log.error("Error building steps from template JSON", e);
        }
        return steps;
    }

    private String createS2SampleResultData() {
        try {
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("mucTieuHeadingHtml", "<p><b>1. Mục tiêu đào tạo (PO)</b></p>");
            data.put("chuanDauRaHeadingHtml", "<p><b>2. Chuẩn đầu ra (PLO)</b></p>");

            // 3 POs matching AcademicCoreSeeder
            List<Map<String, String>> pos = List.of(
                    Map.of("code", "PO1", "content", "Có kiến thức nền tảng vững chắc và chuyên sâu về kỹ thuật phần mềm."),
                    Map.of("code", "PO2", "content", "Có khả năng thiết kế, vận hành và quản lý dự án phần mềm quy mô lớn."),
                    Map.of("code", "PO3", "content", "Có đạo đức nghề nghiệp, trách nhiệm xã hội và năng lực hội nhập quốc tế.")
            );
            data.put("pos", pos);
            data.put("peos", pos);

            // 5 PLOs and 12 PIs matching AcademicCoreSeeder
            List<Map<String, Object>> plos = List.of(
                    Map.of(
                            "code", "PLO1",
                            "name", "Nền tảng Toán & Kỹ thuật",
                            "content", "Áp dụng kiến thức toán học và khoa học máy tính vào xây dựng phần mềm.",
                            "domain", "KNOWLEDGE",
                            "pis", List.of(
                                    Map.of("code", "PI1.1", "content", "Giải thích các khái niệm thuật toán và độ phức tạp tính toán."),
                                    Map.of("code", "PI1.2", "content", "Cài đặt thành thạo các cấu trúc dữ liệu và giải thuật căn bản.")
                            )
                    ),
                    Map.of(
                            "code", "PLO2",
                            "name", "Thiết kế & Kiến trúc Phần mềm",
                            "content", "Thiết kế kiến trúc hệ thống phần mềm đáp ứng yêu cầu phức tạp.",
                            "domain", "SKILL",
                            "pis", List.of(
                                    Map.of("code", "PI2.1", "content", "Phân tích và mô hình hóa yêu cầu hệ thống."),
                                    Map.of("code", "PI2.2", "content", "Thiết kế kiến trúc hướng dịch vụ (Microservices, DDD)."),
                                    Map.of("code", "PI2.3", "content", "Hiện thực hóa mã nguồn an toàn và tối ưu hiệu năng.")
                            )
                    ),
                    Map.of(
                            "code", "PLO3",
                            "name", "Kiểm thử & Đảm bảo chất lượng",
                            "content", "Xây dựng chiến lược kiểm thử tự động và quản lý chất lượng phần mềm.",
                            "domain", "SKILL",
                            "pis", List.of(
                                    Map.of("code", "PI3.1", "content", "Lập kế hoạch kiểm thử đơn vị và tích hợp."),
                                    Map.of("code", "PI3.2", "content", "Phát hiện và sửa lỗi bảo mật theo tiêu chuẩn OWASP.")
                            )
                    ),
                    Map.of(
                            "code", "PLO4",
                            "name", "Quản lý Dự án & Làm việc nhóm",
                            "content", "Áp dụng Agile/Scrum và phối hợp hiệu quả trong nhóm đa ngành.",
                            "domain", "AUTONOMY",
                            "pis", List.of(
                                    Map.of("code", "PI4.1", "content", "Sử dụng các công cụ quản lý dự án Agile/Scrum."),
                                    Map.of("code", "PI4.2", "content", "Trình bày giải pháp kỹ thuật trước hội đồng hoặc khách hàng.")
                            )
                    ),
                    Map.of(
                            "code", "PLO5",
                            "name", "Đạo đức & Trách nhiệm Xã hội",
                            "content", "Tuân thủ pháp luật, đạo đức nghề nghiệp và cam kết học tập suốt đời.",
                            "domain", "ATTITUDE",
                            "pis", List.of(
                                    Map.of("code", "PI5.1", "content", "Tuân thủ quy định sở hữu trí tuệ và bảo mật dữ liệu cá nhân."),
                                    Map.of("code", "PI5.2", "content", "Chủ động cập nhật công nghệ mới và tự học nghiên cứu.")
                            )
                    )
            );
            data.put("plos", plos);

            // Matrix: PO (3) x PLO (5) x PIs
            // PO1: PI1.1, PI1.2, PI2.3
            // PO2: PI2.1, PI2.2, PI3.1, PI4.1
            // PO3: PI5.1, PI5.2
            List<List<List<Boolean>>> matrix = List.of(
                    List.of(
                            List.of(true, true),
                            List.of(false, false, true),
                            List.of(false, false),
                            List.of(false, false),
                            List.of(false, false)
                    ),
                    List.of(
                            List.of(false, false),
                            List.of(true, true, false),
                            List.of(true, false),
                            List.of(true, false),
                            List.of(false, false)
                    ),
                    List.of(
                            List.of(false, false),
                            List.of(false, false, false),
                            List.of(false, false),
                            List.of(false, false),
                            List.of(true, true)
                    )
            );
            data.put("matrix", matrix);

            return objectMapper.writeValueAsString(data);
        } catch (Exception e) {
            log.error("Failed to build S2 resultData", e);
            return "{}";
        }
    }
}
