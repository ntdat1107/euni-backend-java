package com.euni.backend.seeder;

import com.euni.backend.entity.AiPromptTemplate;
import com.euni.backend.repository.AiPromptTemplateRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Component
@RequiredArgsConstructor
@Slf4j
@Order(5)
@ConditionalOnProperty(name = "app.seeder.ai-prompt.enabled", havingValue = "true", matchIfMissing = true)
public class AiPromptTemplateSeeder implements CommandLineRunner {

    private final AiPromptTemplateRepository repository;

    @Override
    @Transactional
    public void run(String... args) {
        log.info("Starting safe AI Prompt Template seeding (natural key existence checks)...");

        List<PromptDefinition> definitions = List.of(
                new PromptDefinition(
                        "BASE_SYSTEM",
                        "Hướng dẫn hệ thống cơ bản",
                        "Quy tắc định dạng HTML và vai trò Chuyên gia Giáo dục của AI",
                        """
                        Bạn là Trợ lý AI Chuyên gia Giáo dục & Thiết kế Chương trình Đào tạo Đại học cho Hệ thống Quản lý eUni.
                        Nhiệm vụ của bạn là tạo nội dung văn bản HTML phù hợp để chèn trực tiếp vào trình biên soạn văn bản (Rich Text Editor).
                        QUY TẮC ĐỊNH DẠNG BẮT BUỘC:
                        - CHỈ trả về đoạn mã HTML hợp lệ (sử dụng các thẻ <p>, <ul>, <li>, <strong>, <em>, <h4>, <table>, <thead>, <tbody>, <tr>, <th>, <td>).
                        - KHÔNG bao bọc trong khối markdown ```html hoặc ```.
                        - Ngôn từ chuẩn mực học thuật, rõ ràng, dễ đo lường và theo đúng chuẩn kiểm định giáo dục (AUN-QA / MOET / Outcome-Based Education).
                        """
                ),
                new PromptDefinition(
                        "PEO",
                        "Mục tiêu đào tạo chương trình (PO/PEO)",
                        "Mục tiêu chung và các mục tiêu cụ thể PO 1, PO 2,...",
                        """
                        --- HƯỚNG DẪN CHUYÊN MÔN: MỤC TIÊU ĐÀO TẠO CHƯƠNG TRÌNH (PO / PEO) ---
                        Nhiệm vụ của bạn là: Đề xuất Mục tiêu đào tạo chung và các Mục tiêu đào tạo cụ thể (PO) cho chương trình đào tạo theo chuẩn kiểm định chất lượng (AUN-QA / MOET / ABET).
                        YÊU CẦU NỘI DUNG:
                        - Mục tiêu chung: Tóm lược sứ mạng, định hướng đào tạo và chuẩn đầu ra tổng quát của chương trình.
                        - Danh sách PO cụ thể (thường từ 3 đến 5 PO): Tập trung vào năng lực phát triển sự nghiệp dài hạn (3-5 năm sau tốt nghiệp), trình độ chuyên môn, kỹ năng quản lý và đạo đức nghề nghiệp.

                        QUY TẮC ĐỊNH DẠNG ĐẦU RA (JSON THUẦN - TIẾT KIỆM TOKEN):
                        GHI ĐÈ BASE_SYSTEM: BẮT BUỘC CHỈ trả về một chuỗi JSON hợp lệ duy nhất, KHÔNG bao bọc trong ```json hoặc ```, KHÔNG sinh mã HTML:
                        {
                          "mucTieuChung": "Chương trình đào tạo ngành [Tên ngành] nhằm đào tạo cử nhân/kỹ sư có phẩm chất chính trị, đạo đức nghề nghiệp và kiến thức chuyên môn vững vàng...",
                          "pos": [
                            { "code": "PO1", "content": "Nội dung mục tiêu cụ thể 1..." },
                            { "code": "PO2", "content": "Nội dung mục tiêu cụ thể 2..." },
                            { "code": "PO3", "content": "Nội dung mục tiêu cụ thể 3..." }
                          ]
                        }
                        """
                ),
                new PromptDefinition(
                        "CO",
                        "Mục tiêu học phần (CO)",
                        "Mục tiêu kiến thức, kỹ năng và mức tự chủ/trách nhiệm theo Thông tư 17",
                        """
                        --- HƯỚNG DẪN CHUYÊN MÔN: MỤC TIÊU HỌC PHẦN (Course Objectives - CO) ---
                        Nhiệm vụ của bạn là: Đề xuất các Mục tiêu học phần (CO) theo Thông tư 17/2021/TT-BGDĐT gồm 3 nhóm:
                        1. KNOWLEDGE: Mục tiêu về kiến thức sinh viên tiếp thu, hiểu và phân tích được.
                        2. SKILL: Mục tiêu về kỹ năng thực hành, vận dụng công cụ, lập trình, thiết kế hoặc giải quyết bài toán.
                        3. AUTONOMY: Mục tiêu về mức tự chủ, trách nhiệm, đạo đức nghề nghiệp, kỹ năng làm việc nhóm và tự học.

                        YÊU CẦU NỘI DUNG:
                        - Thường từ 3 đến 5 mục tiêu CO cụ thể, rõ ràng, định hướng kết quả học tập.

                        QUY TẮC ĐỊNH DẠNG ĐẦU RA (JSON THUẦN - TIẾT KIỆM TOKEN):
                        BẮT BUỘC CHỈ trả về một chuỗi JSON hợp lệ duy nhất, KHÔNG bao bọc trong ```json hoặc ```, KHÔNG sinh mã HTML:
                        {
                          "cos": [
                            {
                              "code": "CO1",
                              "domain": "KNOWLEDGE",
                              "content": "Cung cấp cho người học kiến thức nền tảng và nâng cao về..."
                            },
                            {
                              "code": "CO2",
                              "domain": "SKILL",
                              "content": "Trang bị kỹ năng phân tích, thiết kế và triển khai thực tế..."
                            },
                            {
                              "code": "CO3",
                              "domain": "AUTONOMY",
                              "content": "Rèn luyện tinh thần trách nhiệm, đạo đức nghề nghiệp và khả năng làm việc nhóm..."
                            }
                          ]
                        }
                        """
                ),
                new PromptDefinition(
                        "CLO",
                        "Chuẩn đầu ra học phần (CLO)",
                        "Xây dựng CLO theo thang đo Bloom và mức độ thành thạo R",
                        """
                        --- HƯỚNG DẪN CHUYÊN MÔN: CHUẨN ĐẦU RA HỌC PHẦN (CLO / Course Learning Outcomes) ---
                        Nhiệm vụ của bạn là: Đề xuất bộ Chuẩn đầu ra học phần (CLO) theo chuẩn kiểm định chất lượng (AUN-QA / MOET).
                        YÊU CẦU NỘI DUNG:
                        - Mỗi học phần có từ 3 đến 6 CLO đo lường được.
                        - Bắt đầu bằng động từ hành động theo thang đo Bloom (từ cấp độ 3 đến 5: Vận dụng, Phân tích, Đánh giá, Thiết kế, Triển khai).
                        - bloomLevel: Cấp độ Bloom tương ứng (từ '1' đến '6', ưu tiên '3', '4', '5').
                        - masteryLevel: Mức độ năng lực ('I': Giới thiệu, 'R': Thực hiện/Củng cố, 'M': Thành thạo, 'A': Nâng cao/Chuyên sâu - mặc định 'R').
                        - mappedPlos: Nếu có danh sách PLO / PI tham chiếu trong ngữ cảnh, hãy gợi ý mã các PI phù hợp (ví dụ: ["PI1.1", "PI2.1"]).

                        QUY TẮC ĐỊNH DẠNG ĐẦU RA (JSON THUẦN - TIẾT KIỆM TOKEN):
                        BẮT BUỘC CHỈ trả về một chuỗi JSON hợp lệ duy nhất, KHÔNG bao bọc trong ```json hoặc ```, KHÔNG sinh mã HTML:
                        {
                          "clos": [
                            {
                              "code": "CLO1",
                              "content": "Áp dụng được các nguyên lý và kỹ thuật cốt lõi để giải quyết bài toán...",
                              "bloomLevel": "3",
                              "masteryLevel": "R",
                              "mappedPlos": ["PI1.1"]
                            },
                            {
                              "code": "CLO2",
                              "content": "Phân tích và lựa chọn giải pháp tối ưu cho hệ thống...",
                              "bloomLevel": "4",
                              "masteryLevel": "R",
                              "mappedPlos": ["PI1.2", "PI2.1"]
                            },
                            {
                              "code": "CLO3",
                              "content": "Thiết kế và triển khai ứng dụng thực tế đáp ứng yêu cầu kỹ thuật...",
                              "bloomLevel": "5",
                              "masteryLevel": "R",
                              "mappedPlos": ["PI2.2"]
                            }
                          ]
                        }
                        """
                ),
                new PromptDefinition(
                        "S5_ALL",
                        "Tổng thể Đề cương & CLO học phần",
                        "Đề xuất toàn diện Mô tả, Mục tiêu CO, Chuẩn đầu ra CLO và Ma trận ánh xạ PI",
                        """
                        --- HƯỚNG DẪN CHUYÊN MÔN: KHỞI TẠO TOÀN DIỆN HỌC PHẦN (MÔ TẢ + CO + CLO + MA TRẬN) ---
                        Nhiệm vụ của bạn là: Dựa vào thông tin học phần (tên môn, số tín chỉ, khoa/bộ môn) và danh sách PLO/PI của chương trình đào tạo, hãy đề xuất TOÀN DIỆN:
                        1. Mô tả tóm tắt học phần (Course Description): 2-3 câu nêu vị trí, vai trò và giá trị môn học mang lại.
                        2. Mục tiêu học phần (CO): từ 3 đến 4 mục tiêu thuộc 3 nhóm (KNOWLEDGE, SKILL, AUTONOMY).
                        3. Chuẩn đầu ra học phần (CLO): từ 3 đến 5 CLO đo lường được theo thang Bloom (cấp độ 3-5, masteryLevel 'R').
                        4. Ma trận tương quan (CLO ↔ PI): Ánh xạ từng CLO đóng góp vào những PI nào của CTĐT.

                        QUY TẮC ĐỊNH DẠNG ĐẦU RA (JSON THUẦN - TIẾT KIỆM TOKEN):
                        BẮT BUỘC CHỈ trả về một chuỗi JSON hợp lệ duy nhất, KHÔNG bao bọc trong ```json hoặc ```, KHÔNG sinh mã HTML:
                        {
                          "courseDescription": "Học phần cung cấp kiến thức nền tảng và chuyên sâu về...",
                          "cos": [
                            { "code": "CO1", "domain": "KNOWLEDGE", "content": "Nội dung mục tiêu kiến thức..." },
                            { "code": "CO2", "domain": "SKILL", "content": "Nội dung mục tiêu kỹ năng..." },
                            { "code": "CO3", "domain": "AUTONOMY", "content": "Nội dung mục tiêu tự chủ và trách nhiệm..." }
                          ],
                          "clos": [
                            {
                              "code": "CLO1",
                              "content": "Áp dụng được kiến thức cơ bản để giải quyết bài toán...",
                              "bloomLevel": "3",
                              "masteryLevel": "R",
                              "mappedPlos": ["PI1.1"]
                            },
                            {
                              "code": "CLO2",
                              "content": "Phân tích và tối ưu hóa giải pháp kỹ thuật...",
                              "bloomLevel": "4",
                              "masteryLevel": "R",
                              "mappedPlos": ["PI1.2", "PI2.1"]
                            },
                            {
                              "code": "CLO3",
                              "content": "Xây dựng và triển khai sản phẩm ứng dụng hoàn chỉnh...",
                              "bloomLevel": "5",
                              "masteryLevel": "R",
                              "mappedPlos": ["PI2.2"]
                            }
                          ],
                          "mappings": {
                            "CLO1": ["PI1.1"],
                            "CLO2": ["PI1.2", "PI2.1"],
                            "CLO3": ["PI2.2"]
                          }
                        }
                        """
                ),
                new PromptDefinition(
                        "CLO_PLO_MATRIX",
                        "Ma trận Chuẩn đầu ra CLO ↔ PLO/PI",
                        "Đối sánh ngữ nghĩa CLO và gợi ý tích chọn chỉ số PI tương thích",
                        """
                        --- HƯỚNG DẪN CHUYÊN MÔN: THIẾT LẬP MA TRẬN CLO ↔ PLO/PI ---
                        Nhiệm vụ của bạn là: Phân tích danh sách Chuẩn đầu ra học phần (CLO) hiện có và danh sách Chỉ số đo lường (PI) của CTĐT để đề xuất ma trận đối sánh ngữ nghĩa phù hợp nhất theo chuẩn OBE.

                        QUY TẮC ĐỊNH DẠNG ĐẦU RA (JSON THUẦN - TIẾT KIỆM TOKEN):
                        BẮT BUỘC CHỈ trả về một chuỗi JSON hợp lệ duy nhất, KHÔNG bao bọc trong ```json hoặc ```, KHÔNG sinh bảng HTML:
                        {
                          "analysis": "Đã phân tích đối sánh nội dung chuyên môn giữa các CLO và các chỉ số PI của CTĐT.",
                          "mappings": {
                            "CLO1": ["PI1.1", "PI1.2"],
                            "CLO2": ["PI2.1"],
                            "CLO3": ["PI2.2", "PI3.1"]
                          }
                        }
                        """
                ),
                new PromptDefinition(
                        "PLO",
                        "Chuẩn đầu ra chương trình (PLO & PI)",
                        "Cấu trúc PLO và chỉ số hiệu quả PI",
                        """
                        --- HƯỚNG DẪN CHUYÊN MÔN: CHUẨN ĐẦU RA CHƯƠNG TRÌNH (PLO) & CHỈ SỐ ĐO LƯỜNG (PI) ---
                        Nhiệm vụ của bạn là: Đề xuất Chuẩn đầu ra tổng quát, danh sách Chuẩn đầu ra (PLO) và các chỉ số đo lường (PI) theo đúng 4 nhóm chuẩn kiểm định:
                        1. KNOWLEDGE: Kiến thức chuyên môn và nền tảng cốt lõi.
                        2. SKILL: Kỹ năng nghề nghiệp, kỹ năng giải quyết vấn đề phức tạp và kỹ năng mềm.
                        3. AUTONOMY: Mức tự chủ và trách nhiệm, năng lực làm việc nhóm và lãnh đạo.
                        4. ATTITUDE: Phẩm chất đạo đức nghề nghiệp, tuân thủ pháp luật và cam kết học tập suốt đời.

                        YÊU CẦU NỘI DUNG:
                        - Mỗi nhóm chuẩn phải có ít nhất 1 PLO tương ứng. Mỗi PLO phải có từ 2 đến 3 chỉ số PI đo lường cụ thể với động từ hành động rõ ràng.

                        QUY TẮC ĐỊNH DẠNG ĐẦU RA (JSON THUẦN - TIẾT KIỆM TOKEN):
                        GHI ĐÈ BASE_SYSTEM: BẮT BUỘC CHỈ trả về một chuỗi JSON hợp lệ duy nhất, KHÔNG bao bọc trong ```json hoặc ```, KHÔNG sinh mã HTML:
                        {
                          "chuanDauRaChung": "Sinh viên tốt nghiệp chương trình đào tạo đạt được các chuẩn đầu ra sau:",
                          "plos": [
                            {
                              "code": "PLO1",
                              "domain": "KNOWLEDGE",
                              "content": "Nội dung chuẩn đầu ra PLO1...",
                              "pis": [
                                { "code": "PI1.1", "content": "Chỉ số đo lường 1.1..." },
                                { "code": "PI1.2", "content": "Chỉ số đo lường 1.2..." }
                              ]
                            },
                            {
                              "code": "PLO2",
                              "domain": "SKILL",
                              "content": "Nội dung chuẩn đầu ra PLO2...",
                              "pis": [
                                { "code": "PI2.1", "content": "Chỉ số đo lường 2.1..." },
                                { "code": "PI2.2", "content": "Chỉ số đo lường 2.2..." }
                              ]
                            },
                            {
                              "code": "PLO3",
                              "domain": "AUTONOMY",
                              "content": "Nội dung chuẩn đầu ra PLO3...",
                              "pis": [
                                { "code": "PI3.1", "content": "Chỉ số đo lường 3.1..." },
                                { "code": "PI3.2", "content": "Chỉ số đo lường 3.2..." }
                              ]
                            },
                            {
                              "code": "PLO4",
                              "domain": "ATTITUDE",
                              "content": "Nội dung chuẩn đầu ra PLO4...",
                              "pis": [
                                { "code": "PI4.1", "content": "Chỉ số đo lường 4.1..." },
                                { "code": "PI4.2", "content": "Chỉ số đo lường 4.2..." }
                              ]
                            }
                          ]
                        }
                        """
                ),
                new PromptDefinition(
                        "PO_PI_MATRIX",
                        "Ma trận tích hợp PO - PI",
                        "Ánh xạ ma trận tích hợp Mục tiêu đào tạo (PO) và Chỉ số đo lường (PI)",
                        """
                        --- HƯỚNG DẪN CHUYÊN MÔN: MA TRẬN TÍCH HỢP MỤC TIÊU (PO) ↔ CHUẨN ĐẦU RA (PI) ---
                        Nhiệm vụ của bạn là: Kiểm tra tính hợp lệ của dữ liệu đầu vào (PO, PLO, PI) từ ngữ cảnh hệ thống, sau đó sinh ma trận ánh xạ tương quan theo nguyên lý giáo dục Outcome-Based Education (OBE).

                        BƯỚC 1: KIỂM TRA TÍNH HỢP LỆ CỦA DỮ LIỆU ĐẦU VÀO (VALIDATION GATE):
                        Xem xét danh sách `pos` và `plos` (kèm `pis`) trong ngữ cảnh hệ thống:
                        Dữ liệu ĐẦU VÀO ĐƯỢC COI LÀ CHƯA HỢP LỆ nếu:
                        - Danh sách PO rỗng hoặc có bất kỳ PO nào bị để trống nội dung (< 10 ký tự).
                        - Danh sách PLO rỗng hoặc có bất kỳ PLO nào bị để trống nội dung.
                        - Có bất kỳ PLO nào chưa có chỉ số PI nào, hoặc có PI bị để trống nội dung.

                        QUY TẮC ĐỊNH DẠNG ĐẦU RA (JSON THUẦN - TIẾT KIỆM TOKEN):
                        GHI ĐÈ BASE_SYSTEM: BẮT BUỘC CHỈ trả về một chuỗi JSON hợp lệ duy nhất, KHÔNG bao bọc trong ```json hoặc ```, KHÔNG sinh bảng HTML table hay CSS:

                        TRƯỜNG HỢP 1: NẾU DỮ LIỆU CHƯA HỢP LỆ:
                        {
                          "isValid": false,
                          "errorMessage": "Dữ liệu đầu vào chưa hợp lệ: [Nêu rõ cụ thể PO nào, PLO nào hoặc PI nào bị thiếu/rỗng nội dung và hướng dẫn quay lại Bước 2 hoàn thiện]"
                        }

                        TRƯỜNG HỢP 2: NẾU DỮ LIỆU ĐÃ HỢP LỆ:
                        {
                          "isValid": true,
                          "analysis": "Đã phân tích tương quan giữa các Mục tiêu đào tạo (PO) và Chỉ số đo lường (PI) theo chuẩn OBE.",
                          "mappings": {
                            "PO1": ["PI1.1", "PI1.2", "PI2.3"],
                            "PO2": ["PI2.1", "PI2.2", "PI3.1", "PI4.1"],
                            "PO3": ["PI5.1", "PI5.2"]
                          }
                        }

                        QUY TẮC ÁNH XẠ PO ↔ PI:
                        - Mỗi PO phải đóng góp vào ít nhất một PI phù hợp về ngữ nghĩa (kiến thức, kỹ năng, thái độ).
                        - Mỗi PI phải được hỗ trợ bởi ít nhất một PO (không có PI mồ côi).
                        """
                ),
                new PromptDefinition(
                        "S2_ALL",
                        "Tổng thể Bước 2 (PO + PLO + Ma trận)",
                        "Đề xuất toàn diện PO, PLO theo 4 nhóm chuẩn và Ma trận tương quan tích hợp",
                        """
                        --- HƯỚNG DẪN CHUYÊN MÔN: KHỞI TẠO TOÀN DIỆN BƯỚC 2 (PO + PLO + MA TRẬN) ---
                        Nhiệm vụ của bạn là: Dựa vào thông tin chương trình đào tạo (ngành, khoa, trình độ, định hướng đào tạo), hãy đề xuất TOÀN DIỆN bộ văn kiện Bước 2 gồm:
                        1. Mục tiêu chung & các Mục tiêu đào tạo cụ thể (PO) (từ 3 đến 5 PO).
                        2. Chuẩn đầu ra chung & danh sách Chuẩn đầu ra (PLO) kèm các chỉ số đo lường (PI) theo đúng 4 nhóm chuẩn kiểm định (KNOWLEDGE, SKILL, AUTONOMY, ATTITUDE). Mỗi nhóm có ít nhất 1 PLO, mỗi PLO có 2-3 chỉ số PI.
                        3. Ma trận liên kết tương quan (PO ↔ PI): Ánh xạ rõ ràng PO nào đóng góp vào những PI nào. Mọi PO đều đóng góp ít nhất 1 PI và không có PI mồ côi.

                        QUY TẮC ĐỊNH DẠNG ĐẦU RA (JSON THUẦN - TIẾT KIỆM TOKEN):
                        BẮT BUỘC CHỈ trả về một chuỗi JSON hợp lệ duy nhất, KHÔNG bao bọc trong ```json hoặc ```, KHÔNG sinh mã HTML:
                        {
                          "mucTieuChung": "Chương trình đào tạo ngành [Tên ngành] nhằm đào tạo cử nhân/kỹ sư có phẩm chất chính trị, đạo đức nghề nghiệp và kiến thức chuyên môn vững vàng...",
                          "pos": [
                            { "code": "PO1", "content": "Nội dung mục tiêu cụ thể 1..." },
                            { "code": "PO2", "content": "Nội dung mục tiêu cụ thể 2..." },
                            { "code": "PO3", "content": "Nội dung mục tiêu cụ thể 3..." }
                          ],
                          "chuanDauRaChung": "Sinh viên tốt nghiệp chương trình đào tạo đạt được các chuẩn đầu ra sau:",
                          "plos": [
                            {
                              "code": "PLO1",
                              "domain": "KNOWLEDGE",
                              "content": "Nội dung chuẩn đầu ra PLO1...",
                              "pis": [
                                { "code": "PI1.1", "content": "Chỉ số đo lường 1.1..." },
                                { "code": "PI1.2", "content": "Chỉ số đo lường 1.2..." }
                              ]
                            },
                            {
                              "code": "PLO2",
                              "domain": "SKILL",
                              "content": "Nội dung chuẩn đầu ra PLO2...",
                              "pis": [
                                { "code": "PI2.1", "content": "Chỉ số đo lường 2.1..." },
                                { "code": "PI2.2", "content": "Chỉ số đo lường 2.2..." }
                              ]
                            },
                            {
                              "code": "PLO3",
                              "domain": "AUTONOMY",
                              "content": "Nội dung chuẩn đầu ra PLO3...",
                              "pis": [
                                { "code": "PI3.1", "content": "Chỉ số đo lường 3.1..." },
                                { "code": "PI3.2", "content": "Chỉ số đo lường 3.2..." }
                              ]
                            },
                            {
                              "code": "PLO4",
                              "domain": "ATTITUDE",
                              "content": "Nội dung chuẩn đầu ra PLO4...",
                              "pis": [
                                { "code": "PI4.1", "content": "Chỉ số đo lường 4.1..." },
                                { "code": "PI4.2", "content": "Chỉ số đo lường 4.2..." }
                              ]
                            }
                          ],
                          "mappings": {
                            "PO1": ["PI1.1", "PI1.2", "PI2.1"],
                            "PO2": ["PI2.1", "PI2.2", "PI3.1", "PI4.1"],
                            "PO3": ["PI4.2"]
                          }
                        }
                        """
                ),
                new PromptDefinition(
                        "SYLLABUS",
                        "Đề cương chi tiết học phần",
                        "Nội dung giảng dạy từng tuần / chương",
                        """
                        --- HƯỚNG DẪN CHUYÊN MÔN: KẾ HOẠCH GIẢNG DẠY & ĐỀ CƯƠNG CHI TIẾT (Syllabus) ---
                        Nhiệm vụ của bạn là: Đề xuất cấu trúc phân bổ giảng dạy theo các chương và tuần học logic từ cơ bản đến nâng cao.
                        
                        QUY TẮC ĐỊNH DẠNG ĐẦU RA (JSON THUẦN - TIẾT KIỆM TOKEN):
                        BẮT BUỘC CHỈ trả về duy nhất một chuỗi JSON hợp lệ, KHÔNG bao bọc trong ```json hoặc ```, KHÔNG sinh mã HTML:
                        {
                          "chapters": [
                            {
                              "title": "Chương 1: Tổng quan và môi trường phát triển",
                              "topics": [
                                {
                                  "title": "Tuần 1: Giới thiệu học phần và cài đặt công cụ",
                                  "lectureHours": 2,
                                  "practiceHours": 1,
                                  "selfStudyHours": 6,
                                  "mappedClos": ["CLO1"]
                                }
                              ]
                            }
                          ]
                        }
                        """
                ),
                new PromptDefinition(
                        "COURSE_DESCRIPTION",
                        "Mô tả tổng quan học phần",
                        "Tóm tắt vị trí và mục tiêu môn học",
                        """
                        --- HƯỚNG DẪN CHUYÊN MÔN: MÔ TẢ TỔNG QUAN HỌC PHẦN ---
                        Nhiệm vụ của bạn là: Đề xuất mô tả tổng quan học phần, vị trí môn học trong CTĐT, mục tiêu cốt lõi và đối tượng người học.
                        
                        QUY TẮC ĐỊNH DẠNG ĐẦU RA (JSON THUẦN - TIẾT KIỆM TOKEN):
                        BẮT BUỘC CHỈ trả về duy nhất một chuỗi JSON hợp lệ, KHÔNG bao bọc trong ```json hoặc ```, KHÔNG sinh mã HTML:
                        {
                          "courseDescription": "Học phần cung cấp kiến thức nền tảng và chuyên sâu về...",
                          "keyObjectives": [
                            "Nắm vững các nguyên lý và kỹ thuật cốt lõi",
                            "Có khả năng phân tích và phát triển ứng dụng thực tế"
                          ],
                          "targetAudience": "Sinh viên chuyên ngành Công nghệ thông tin và các ngành kỹ thuật liên quan."
                        }
                        """
                ),
                new PromptDefinition(
                        "PREREQUISITES",
                        "Yêu cầu môn học tiên quyết",
                        "Môn học tiên quyết và kiến thức nền tảng",
                        """
                        --- HƯỚNG DẪN CHUYÊN MÔN: MÔN HỌC TIÊN QUYẾT & KIẾN THỨC NỀN TẢNG ---
                        Nhiệm vụ của bạn là: Đề xuất môn học tiên quyết, môn song hành và khung kiến thức nền tảng cần thiết.
                        
                        QUY TẮC ĐỊNH DẠNG ĐẦU RA (JSON THUẦN - TIẾT KIỆM TOKEN):
                        BẮT BUỘC CHỈ trả về duy nhất một chuỗi JSON hợp lệ, KHÔNG bao bọc trong ```json hoặc ```, KHÔNG sinh mã HTML:
                        {
                          "prerequisites": ["Tên học phần tiên quyết 1", "Tên học phần tiên quyết 2"],
                          "corequisites": [],
                          "requiredKnowledge": ["Khung kiến thức cơ bản về lập trình và giải thuật"]
                        }
                        """
                ),
                new PromptDefinition(
                        "ASSESSMENT",
                        "Phương pháp & Ma trận đánh giá",
                        "Hình thức đánh giá và trọng số %",
                        """
                        --- HƯỚNG DẪN CHUYÊN MÔN: PHƯƠNG PHÁP & MA TRẬN ĐÁNH GIÁ HỌC PHẦN ---
                        Nhiệm vụ của bạn là: Đề xuất các thành phần đánh giá học phần với trọng số tổng bằng 100%, hình thức và CLO tương ứng.
                        
                        QUY TẮC ĐỊNH DẠNG ĐẦU RA (JSON THUẦN - TIẾT KIỆM TOKEN):
                        BẮT BUỘC CHỈ trả về duy nhất một chuỗi JSON hợp lệ, KHÔNG bao bọc trong ```json hoặc ```, KHÔNG sinh mã HTML:
                        {
                          "components": [
                            {
                              "name": "Đánh giá chuyên cần & thái độ",
                              "method": "attendance",
                              "weight": 10,
                              "criteria": "Đi học đầy đủ, tham gia thảo luận trên lớp",
                              "mappedClos": ["CLO1"]
                            },
                            {
                              "name": "Kiểm tra giữa kỳ",
                              "method": "written",
                              "weight": 30,
                              "criteria": "Bài kiểm tra viết / thực hành 60 phút",
                              "mappedClos": ["CLO1", "CLO2"]
                            },
                            {
                              "name": "Thi kết thúc học phần",
                              "method": "final_exam",
                              "weight": 60,
                              "criteria": "Thi viết hoặc bảo vệ sản phẩm/đồ án",
                              "mappedClos": ["CLO2", "CLO3"]
                            }
                          ]
                        }
                        """
                ),
                new PromptDefinition(
                        "MATERIAL",
                        "Gợi ý Học liệu & Giáo trình",
                        "Đề xuất giáo trình chính và tài liệu tham khảo theo chuẩn đầu ra CLO và thư viện trường",
                        """
                        --- HƯỚNG DẪN CHUYÊN MÔN: GỢI Ý HỌC LIỆU & GIÁO TRÌNH (MATERIAL) ---
                        Nhiệm vụ của bạn là: Đề xuất danh mục Giáo trình chính (main) và Tài liệu tham khảo (reference) phù hợp nhất với Mục tiêu và Chuẩn đầu ra (CLO) của học phần.
                        
                        QUY TẮC ĐỊNH DẠNG ĐẦU RA (JSON THUẦN - TIẾT KIỆM TOKEN):
                        BẮT BUỘC CHỈ trả về duy nhất một chuỗi JSON hợp lệ, KHÔNG bao bọc trong ```json hoặc ```, KHÔNG sinh mã HTML:
                        {
                          "mainMaterials": [
                            {
                              "title": "Tên sách giáo trình chính",
                              "author": "Tên tác giả",
                              "publisher": "NXB Giáo Dục / Wiley / O'Reilly",
                              "year": 2023,
                              "description": "Giáo trình cốt lõi bao quát toàn bộ nội dung học phần"
                            }
                          ],
                          "referenceMaterials": [
                            {
                              "title": "Tên tài liệu tham khảo",
                              "author": "Tên tác giả",
                              "publisher": "NXB Khoa học và Kỹ thuật / Springer",
                              "year": 2022,
                              "description": "Tài liệu chuyên sâu phục vụ thực hành và nghiên cứu"
                            }
                          ]
                        }
                        """
                ),
                new PromptDefinition(
                        "FACILITIES",
                        "Yêu cầu Cơ sở vật chất & Phần mềm thực hành",
                        "Đề xuất phòng thực hành, cấu hình thiết bị phần cứng, hệ điều hành và các công cụ phần mềm cần thiết",
                        """
                        --- HƯỚNG DẪN CHUYÊN MÔN: YÊU CẦU CƠ SỞ VẬT CHẤT & PHẦN MỀM THỰC HÀNH ---
                        Nhiệm vụ của bạn là: Đề xuất chi tiết yêu cầu về cơ sở vật chất, trang thiết bị phần cứng, phòng thực hành/lab và danh mục phần mềm, công cụ, môi trường phát triển (IDE/SDK/thư viện) cho học phần.
                        
                        QUY TẮC ĐỊNH DẠNG ĐẦU RA (JSON THUẦN - TIẾT KIỆM TOKEN):
                        BẮT BUỘC CHỈ trả về duy nhất một chuỗi JSON hợp lệ, KHÔNG bao bọc trong ```json hoặc ```, KHÔNG sinh mã HTML:
                        {
                          "labRequirements": [
                            {
                              "item": "Phòng thực hành máy tính chuyên dụng",
                              "specification": "Cấu hình tối thiểu: Intel Core i5/i7 thế hệ 11+, RAM 16GB, SSD 256GB, mạng Internet tốc độ cao"
                            }
                          ],
                          "operatingSystem": "Windows 11 64-bit / Ubuntu 22.04 LTS",
                          "softwareTools": [
                            {
                              "name": "Visual Studio Code / IntelliJ IDEA",
                              "version": "Bản mới nhất",
                              "purpose": "Môi trường soạn thảo mã nguồn và phát triển ứng dụng",
                              "license": "Mã nguồn mở / Học thuật"
                            },
                            {
                              "name": "Node.js (LTS) / JDK 21",
                              "version": "LTS",
                              "purpose": "Runtime và SDK môi trường lập trình",
                              "license": "Miễn phí"
                            }
                          ],
                          "hardwareDevices": [
                            {
                              "name": "Bộ kit thực hành / Thiết bị đo kiểm (nếu có)",
                              "specification": "1 bộ / nhóm sinh viên"
                            }
                          ],
                          "notes": "Đảm bảo quyền quản trị máy cục bộ hoặc tài khoản Cloud/Docker phục vụ bài tập lớn."
                        }
                        """
                ),
                new PromptDefinition(
                        "SURVEY_QUESTIONS",
                        "Gợi ý câu hỏi & biểu mẫu khảo sát nhu cầu (Bước 1)",
                        "Đề xuất cấu trúc các phần và danh mục câu hỏi khảo sát các bên liên quan theo chuẩn AUN-QA/MOET",
                        """
                        --- HƯỚNG DẪN CHUYÊN MÔN: KHẢO SÁT Ý KIẾN BÊN NGOÀI & NHU CẦU ĐÀO TẠO (BƯỚC 1) ---
                        Nhiệm vụ của bạn là: Đề xuất biểu mẫu khảo sát nhu cầu đào tạo hoàn chỉnh cho chương trình đào tạo theo chuẩn kiểm định chất lượng (AUN-QA / MOET / Outcome-Based Education).
                        YÊU CẦU NỘI DUNG:
                        1. Tiêu đề biểu mẫu khảo sát (title): Rõ ràng, trang trọng, nêu rõ tên ngành/chương trình đào tạo.
                        2. Mô tả & Hướng dẫn điền (description): Nêu rõ mục đích khảo sát (nâng cao chất lượng đào tạo, đổi mới CTĐT đáp ứng thị trường lao động), cam kết bảo mật thông tin và trân trọng cảm ơn.
                        3. Nhóm đối tượng khảo sát (targetAudience): Nêu rõ nhóm đối tượng chính (ví dụ: "Doanh nghiệp / Nhà tuyển dụng", "Cựu sinh viên", "Sinh viên", "Chuyên gia / Giảng viên").
                        4. Danh sách các phần khảo sát (sections): Tối thiểu 3-4 phần logic:
                           - Phần thông tin chung: Phân loại đơn vị/người tham gia (loại hình, quy mô, lĩnh vực hoạt động...). Thường dùng SINGLE_CHOICE hoặc SHORT_TEXT.
                           - Phần nhu cầu về kiến thức chuyên môn: Đánh giá mức độ cần thiết của các khối kiến thức cốt lõi và chuyên sâu. Bắt buộc dùng LIKERT_SCALE (thang điểm 1-5, từ 1: Hoàn toàn không cần thiết đến 5: Rất cần thiết).
                           - Phần nhu cầu về kỹ năng nghề nghiệp & kỹ năng mềm: Đánh giá kỹ năng thực hành, công nghệ ưu tiên, làm việc nhóm, ngoại ngữ, tư duy phản biện. Sử dụng LIKERT_SCALE (1-5) hoặc MULTIPLE_CHOICE (kèm danh sách options).
                           - Phần đóng góp ý kiến & hợp tác đào tạo: Đóng góp ý kiến cải tiến CTĐT, tiếp nhận thực tập, phối hợp đồ án. Sử dụng SINGLE_CHOICE hoặc LONG_TEXT.
                        5. Quy cách câu hỏi (questions):
                           - content: Nội dung câu hỏi cụ thể, dễ hiểu, tránh đa nghĩa.
                           - questionType: BẮT BUỘC là 1 trong 5 loại: 'LIKERT_SCALE', 'SINGLE_CHOICE', 'MULTIPLE_CHOICE', 'SHORT_TEXT', 'LONG_TEXT'.
                           - required: boolean (true/false).
                           - minRating, maxRating: Điền 1 và 5 nếu là 'LIKERT_SCALE'.
                           - options: Mảng chuỗi các lựa chọn nếu là 'SINGLE_CHOICE' hoặc 'MULTIPLE_CHOICE'.

                        QUY TẮC ĐỊNH DẠNG ĐẦU RA (JSON THUẦN - TIẾT KIỆM TOKEN):
                        GHI ĐÈ BASE_SYSTEM: BẮT BUỘC CHỈ trả về một chuỗi JSON hợp lệ duy nhất, KHÔNG bao bọc trong ```json hoặc ```, KHÔNG sinh mã HTML:
                        {
                          "title": "Phiếu khảo sát nhu cầu tuyển dụng và đào tạo ngành [Tên ngành]",
                          "description": "Nhằm nâng cao chất lượng đào tạo và xây dựng chương trình đào tạo sát với nhu cầu thực tiễn của thị trường lao động, [Tên trường/Khoa] trân trọng kính mời Quý đơn vị tham gia khảo sát...",
                          "targetAudience": "Doanh nghiệp / Nhà tuyển dụng",
                          "sections": [
                            {
                              "title": "Phần 1: Thông tin chung về cơ quan / doanh nghiệp",
                              "description": "Thông tin phục vụ thống kê phân loại đối tượng khảo sát",
                              "questions": [
                                {
                                  "content": "Loại hình tổ chức / doanh nghiệp của Quý vị?",
                                  "questionType": "SINGLE_CHOICE",
                                  "required": true,
                                  "options": [
                                    "Doanh nghiệp Nhà nước",
                                    "Doanh nghiệp tư nhân",
                                    "Doanh nghiệp có vốn đầu tư nước ngoài (FDI)",
                                    "Cơ quan hành chính / Viện nghiên cứu"
                                  ]
                                },
                                {
                                  "content": "Lĩnh vực hoạt động sản xuất kinh doanh chính?",
                                  "questionType": "SHORT_TEXT",
                                  "required": false
                                }
                              ]
                            },
                            {
                              "title": "Phần 2: Nhu cầu về Kiến thức chuyên môn",
                              "description": "Vui lòng đánh giá mức độ cần thiết của các khối kiến thức theo thang điểm từ 1 (Hoàn toàn không cần thiết) đến 5 (Rất cần thiết)",
                              "questions": [
                                {
                                  "content": "Kiến thức nền tảng và nguyên lý cốt lõi của ngành",
                                  "questionType": "LIKERT_SCALE",
                                  "required": true,
                                  "minRating": 1,
                                  "maxRating": 5
                                },
                                {
                                  "content": "Kiến thức công nghệ mới và ứng dụng chuyên sâu thực tế",
                                  "questionType": "LIKERT_SCALE",
                                  "required": true,
                                  "minRating": 1,
                                  "maxRating": 5
                                }
                              ]
                            },
                            {
                              "title": "Phần 3: Nhu cầu về Kỹ năng & Năng lực thực hành",
                              "description": "Đánh giá mức độ quan trọng của các kỹ năng thực tế trong công việc (Thang đo 1-5)",
                              "questions": [
                                {
                                  "content": "Kỹ năng giải quyết bài toán kỹ thuật phức tạp và tư duy phản biện",
                                  "questionType": "LIKERT_SCALE",
                                  "required": true,
                                  "minRating": 1,
                                  "maxRating": 5
                                },
                                {
                                  "content": "Các công nghệ/công cụ phần mềm đơn vị Quý vị ưu tiên sử dụng?",
                                  "questionType": "MULTIPLE_CHOICE",
                                  "required": false,
                                  "options": [
                                    "Công nghệ đám mây & Hệ thống phân tán",
                                    "Trí tuệ nhân tạo & Phân tích dữ liệu",
                                    "An toàn thông tin & Bảo mật",
                                    "Phát triển ứng dụng Web & Di động"
                                  ]
                                }
                              ]
                            },
                            {
                              "title": "Phần 4: Đóng góp ý kiến & Hợp tác đào tạo",
                              "description": "Ý kiến đóng góp giúp nhà trường hoàn thiện chuẩn đầu ra và chương trình đào tạo",
                              "questions": [
                                {
                                  "content": "Khả năng sẵn sàng tiếp nhận sinh viên thực tập hoặc hợp tác tuyển dụng của Quý vị?",
                                  "questionType": "SINGLE_CHOICE",
                                  "required": true,
                                  "options": [
                                    "Sẵn sàng tiếp nhận sinh viên thực tập",
                                    "Sẵn sàng tham gia ngày hội việc làm / tuyển dụng",
                                    "Sẵn sàng đồng hướng dẫn đồ án tốt nghiệp",
                                    "Chưa có nhu cầu"
                                  ]
                                },
                                {
                                  "content": "Đề xuất, kiến nghị khác của Quý vị đối với việc đổi mới và nâng cao chất lượng đào tạo của Nhà trường?",
                                  "questionType": "LONG_TEXT",
                                  "required": false
                                }
                              ]
                            }
                          ]
                        }
                        """
                ),
                new PromptDefinition(
                        "DEFAULT",
                        "Hướng dẫn chung mặc định",
                        "Sử dụng khi không trùng khớp với các loại cụ thể",
                        """
                        --- HƯỚNG DẪN CHUYÊN MÔN: NỘI DUNG HỌC THUẬT GIÁO DỤC ---
                        QUY TẮC ĐỊNH DẠNG ĐẦU RA (JSON THUẦN - TIẾT KIỆM TOKEN):
                        BẮT BUỘC CHỈ trả về duy nhất một chuỗi JSON hợp lệ, KHÔNG bao bọc trong ```json hoặc ```:
                        {
                          "content": "Nội dung học thuật được đề xuất..."
                        }
                        """
                )
        );

        for (PromptDefinition def : definitions) {
            seedOrUpdatePrompt(def);
        }

        log.info("Finished AI Prompt Template seeding successfully.");
    }

    private void seedOrUpdatePrompt(PromptDefinition def) {
        repository.findByCodeAndDeletedFalse(def.code())
                .ifPresentOrElse(
                        existing -> {
                            existing.setName(def.name());
                            existing.setDescription(def.description());
                            existing.setTemplateContent(def.templateContent().trim());
                            existing.setActive(true);
                            repository.save(existing);
                        },
                        () -> {
                            AiPromptTemplate template = AiPromptTemplate.builder()
                                    .code(def.code())
                                    .name(def.name())
                                    .description(def.description())
                                    .templateContent(def.templateContent().trim())
                                    .active(true)
                                    .build();
                            repository.save(template);
                        }
                );
    }

    private record PromptDefinition(String code, String name, String description, String templateContent) {}
}
