package com.euni.backend.service;

import com.euni.backend.dto.request.AiGenerateRequest;
import com.euni.backend.repository.AiPromptTemplateRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

@Slf4j
@Component
@RequiredArgsConstructor
public class AiPromptResolver {

    private final AiPromptTemplateRepository templateRepository;

    private static final Map<String, String> DEFAULT_PROMPTS = Map.ofEntries(
            Map.entry("BASE_SYSTEM", """
                Bạn là Trợ lý AI Chuyên gia Giáo dục & Thiết kế Chương trình Đào tạo Đại học cho Hệ thống Quản lý eUni.
                Nhiệm vụ của bạn là phân tích và sinh dữ liệu cấu trúc JSON chuẩn xác để phục vụ hệ thống quản lý học thuật.
                QUY TẮC ĐỊNH DẠNG BẮT BUỘC:
                - BẮT BUỘC CHỈ trả về duy nhất một chuỗi JSON hợp lệ, KHÔNG bao bọc trong ```json hoặc ```, KHÔNG sinh bất kỳ văn bản giải thích hay mã HTML nào ngoài cấu trúc JSON.
                - Ngôn từ chuẩn mực học thuật, rõ ràng, dễ đo lường và theo đúng chuẩn kiểm định giáo dục (AUN-QA / MOET / Outcome-Based Education).
                """),
            Map.entry("PEO", """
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
                """),
            Map.entry("CO", """
                --- HƯỚNG DẪN CHUYÊN MÔN: MỤC TIÊU HỌC PHẦN (Course Objectives - CO) ---
                Nhiệm vụ của bạn là: Đề xuất các Mục tiêu học phần (CO) theo Thông tư 17/2021/TT-BGDĐT gồm 3 nhóm:
                1. KNOWLEDGE: Mục tiêu về kiến thức sinh viên tiếp thu, hiểu và phân tích được.
                2. SKILL: Mục tiêu về kỹ năng thực hành, vận dụng công cụ, lập trình, thiết kế hoặc giải quyết bài toán.
                3. AUTONOMY: Mục tiêu về mức tự chủ, trách nhiệm, đạo đức nghề nghiệp, kỹ năng làm việc nhóm và tự học.

                YÊU CẦU NỘI DUNG:
                - Thường từ 3 đến 5 mục tiêu CO cụ thể, rõ ràng, định hướng kết quả học tập.

                QUY TẮC ĐỊNH DẠNG ĐẦU RA (JSON THUẦN - TIẾT KIỆM TOKEN):
                GHI ĐÈ BASE_SYSTEM: BẮT BUỘC CHỈ trả về một chuỗi JSON hợp lệ duy nhất, KHÔNG bao bọc trong ```json hoặc ```, KHÔNG sinh mã HTML:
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
                """),
            Map.entry("CLO", """
                --- HƯỚNG DẪN CHUYÊN MÔN: CHUẨN ĐẦU RA HỌC PHẦN (CLO / Course Learning Outcomes) ---
                Nhiệm vụ của bạn là: Đề xuất bộ Chuẩn đầu ra học phần (CLO) theo chuẩn kiểm định chất lượng (AUN-QA / MOET).
                YÊU CẦU NỘI DUNG:
                - Mỗi học phần có từ 3 đến 6 CLO đo lường được.
                - Bắt đầu bằng động từ hành động theo thang đo Bloom (từ cấp độ 3 đến 5: Vận dụng, Phân tích, Đánh giá, Thiết kế, Triển khai).
                - bloomLevel: Cấp độ Bloom tương ứng (từ '1' đến '6', ưu tiên '3', '4', '5').
                - masteryLevel: Mức độ năng lực ('I': Giới thiệu, 'R': Thực hiện/Củng cố, 'M': Thành thạo, 'A': Nâng cao/Chuyên sâu - mặc định 'R').
                - mappedPlos: Nếu có danh sách PLO / PI tham chiếu trong ngữ cảnh, hãy gợi ý mã các PI phù hợp (ví dụ: ["PI1.1", "PI2.1"]).

                QUY TẮC ĐỊNH DẠNG ĐẦU RA (JSON THUẦN - TIẾT KIỆM TOKEN):
                GHI ĐÈ BASE_SYSTEM: BẮT BUỘC CHỈ trả về một chuỗi JSON hợp lệ duy nhất, KHÔNG bao bọc trong ```json hoặc ```, KHÔNG sinh mã HTML:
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
                """),
            Map.entry("S5_ALL", """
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
                """),
            Map.entry("CLO_PLO_MATRIX", """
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
                """),
            Map.entry("PLO", """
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
                """),
            Map.entry("SYLLABUS", """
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
                """),
            Map.entry("COURSE_DESCRIPTION", """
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
                """),
            Map.entry("PREREQUISITES", """
                --- HƯỚNG DẪN CHUYÊN MÔN: MÔN HỌC TIÊN QUYẾT & KIẾN THỨC NỀN TẢNG ---
                Nhiệm vụ của bạn là: Đề xuất môn học tiên quyết, môn song hành và khung kiến thức nền tảng cần thiết.
                
                QUY TẮC ĐỊNH DẠNG ĐẦU RA (JSON THUẦN - TIẾT KIỆM TOKEN):
                BẮT BUỘC CHỈ trả về duy nhất một chuỗi JSON hợp lệ, KHÔNG bao bọc trong ```json hoặc ```, KHÔNG sinh mã HTML:
                {
                  "prerequisites": ["Tên học phần tiên quyết 1", "Tên học phần tiên quyết 2"],
                  "corequisites": [],
                  "requiredKnowledge": ["Khung kiến thức cơ bản về lập trình và giải thuật"]
                }
                """),
            Map.entry("ASSESSMENT", """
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
                """),
            Map.entry("PO_PI_MATRIX", """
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
                """),
            Map.entry("S2_ALL", """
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
                """),
            Map.entry("MATERIAL", """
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
                      "description": "Giáo trình cốt lõi bao quát toàn bộ kiến thức học phần"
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
                """),
            Map.entry("FACILITIES", """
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
                """),
            Map.entry("SURVEY_QUESTIONS", """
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
                """),
            Map.entry("DEFAULT", """
                --- HƯỚNG DẪN CHUYÊN MÔN: NỘI DUNG HỌC THUẬT GIÁO DỤC ---
                QUY TẮC ĐỊNH DẠNG ĐẦU RA (JSON THUẦN - TIẾT KIỆM TOKEN):
                BẮT BUỘC CHỈ trả về duy nhất một chuỗi JSON hợp lệ, KHÔNG bao bọc trong ```json hoặc ```:
                {
                  "content": "Nội dung học thuật được đề xuất..."
                }
                """)
    );

    public String buildFullPrompt(AiGenerateRequest request) {
        String userPrompt = request.getPrompt() != null ? request.getPrompt() : "";
        String action = request.getAction() != null ? request.getAction() : "";
        String promptCode = resolvePromptCode(request.getContentType());

        StringBuilder sb = new StringBuilder();
        sb.append("""
            Bạn là Trợ lý AI Chuyên gia Giáo dục & Thiết kế Chương trình Đào tạo Đại học cho Hệ thống Quản lý eUni.
            Nhiệm vụ của bạn là phân tích và sinh dữ liệu cấu trúc JSON chuẩn xác để phục vụ hệ thống quản lý học thuật.
            QUY TẮC ĐỊNH DẠNG BẮT BUỘC:
            - BẮT BUỘC CHỈ trả về duy nhất một chuỗi JSON hợp lệ, KHÔNG bao bọc trong ```json hoặc ```, KHÔNG sinh bất kỳ văn bản giải thích hay mã HTML nào ngoài cấu trúc JSON.
            - Sử dụng đúng tên các khóa (keys) theo hướng dẫn bên dưới.
            - Trong JSON trả về, LUÔN KÈM THEO trường "suggestedFollowUps": ["Gợi ý 1...", "Gợi ý 2...", "Gợi ý 3..."] gồm 3 câu lệnh/câu hỏi ngắn gọn, thực tế để người dùng có thể nhấp chọn hỏi tiếp nhằm tinh chỉnh hoặc mở rộng kết quả này.
            """).append("\n\n");
        sb.append(getPromptTemplateContent(promptCode)).append("\n\n");

        if (request.getMetadata() != null && !request.getMetadata().isEmpty()) {
            sb.append("--- THÔNG TIN CHƯƠNG TRÌNH ĐÀO TẠO & NGỮ CẢNH HỆ THỐNG ---\n");
            appendFormattedMetadata(sb, request.getMetadata());
            sb.append("\n");
        }

        if (request.getCurrentDraft() != null) {
            String draftStr;
            if (request.getCurrentDraft() instanceof String str) {
                draftStr = str;
            } else {
                try {
                    draftStr = new com.fasterxml.jackson.databind.ObjectMapper()
                            .writerWithDefaultPrettyPrinter()
                            .writeValueAsString(request.getCurrentDraft());
                } catch (Exception e) {
                    draftStr = String.valueOf(request.getCurrentDraft());
                }
            }
            if (!draftStr.isBlank()) {
                sb.append("--- BẢN THIẾT KẾ HIỆN TẠI (CURRENT DRAFT CẦN TINH CHỈNH HOẶC KẾ THỪA) ---\n");
                sb.append("(Dưới đây là cấu trúc JSON hiện có từ lượt trước. Hãy bảo toàn dữ liệu sẵn có, kế thừa và tinh chỉnh/bổ sung trên nền bản này theo yêu cầu mới nhất của người dùng):\n");
                sb.append(draftStr).append("\n\n");
            }
        }

        if (request.getHistory() != null && !request.getHistory().isEmpty()) {
            sb.append("--- TIẾN TRÌNH HỘI THOẠI TRƯỚC ĐÓ (CONVERSATION HISTORY) ---\n");
            List<Map<String, String>> hist = request.getHistory();
            int startIdx = Math.max(0, hist.size() - 6);
            for (int i = startIdx; i < hist.size(); i++) {
                Map<String, String> msg = hist.get(i);
                if (msg == null) continue;
                String role = msg.get("role");
                String content = msg.get("content");
                if (content == null || content.isBlank()) continue;
                String sender = "assistant".equalsIgnoreCase(role) ? "Trợ lý AI" : "Người dùng";
                if ("assistant".equalsIgnoreCase(role) && content.length() > 300) {
                    content = content.substring(0, 300) + "... [Đã cấu trúc dữ liệu JSON]";
                }
                sb.append(sender).append(": ").append(content).append("\n");
            }
            sb.append("\n");
        }

        if (!action.isEmpty()) {
            sb.append("Tác vụ cụ thể: ").append(action).append("\n");
        }
        sb.append("Yêu cầu mới nhất của người dùng: ").append(userPrompt);
        return sb.toString();
    }

    private void appendFormattedMetadata(StringBuilder sb, Map<String, Object> metadata) {
        metadata.forEach((k, v) -> {
            if (v == null) return;

            if ("pos".equalsIgnoreCase(k) && v instanceof List<?> list && !list.isEmpty()) {
                sb.append("\n[MỤC TIÊU ĐÀO TẠO (PO) THAM CHIẾU HIỆN CÓ]:\n");
                sb.append("(Lưu ý: Dưới đây là danh sách PO đã được thiết lập, hãy tham chiếu để xây dựng PLO/Ma trận tương thích):\n");
                for (Object item : list) {
                    if (item instanceof Map<?, ?> map) {
                        Object codeObj = map.get("code");
                        Object contentObj = map.get("content");
                        String code = codeObj != null ? String.valueOf(codeObj) : "PO";
                        String content = contentObj != null ? String.valueOf(contentObj) : "";
                        sb.append("  * ").append(code).append(": ").append(content).append("\n");
                    } else {
                        sb.append("  * ").append(item).append("\n");
                    }
                }
            } else if ("plos".equalsIgnoreCase(k) && v instanceof List<?> list && !list.isEmpty()) {
                sb.append("\n[CHUẨN ĐẦU RA (PLO & PI) THAM CHIẾU HIỆN CÓ]:\n");
                sb.append("(Lưu ý: Dưới đây là danh sách PLO & PI đã được thiết lập, hãy tham chiếu để xây dựng PO/Ma trận tương thích):\n");
                for (Object item : list) {
                    if (item instanceof Map<?, ?> map) {
                        Object codeObj = map.get("code");
                        Object domainObj = map.get("domain");
                        Object contentObj = map.get("content");
                        String code = codeObj != null ? String.valueOf(codeObj) : "PLO";
                        String domain = domainObj != null ? String.valueOf(domainObj) : "";
                        String content = contentObj != null ? String.valueOf(contentObj) : "";
                        sb.append("  * ").append(code).append(domain.isEmpty() ? "" : " (" + domain + ")").append(": ").append(content).append("\n");
                        Object pisObj = map.get("pis");
                        if (pisObj instanceof List<?> pisList) {
                            for (Object pi : pisList) {
                                if (pi instanceof Map<?, ?> piMap) {
                                    Object piCodeObj = piMap.get("code");
                                    Object piContentObj = piMap.get("content");
                                    String piCode = piCodeObj != null ? String.valueOf(piCodeObj) : "PI";
                                    String piContent = piContentObj != null ? String.valueOf(piContentObj) : "";
                                    sb.append("    - ").append(piCode).append(": ").append(piContent).append("\n");
                                } else {
                                    sb.append("    - ").append(pi).append("\n");
                                }
                            }
                        }
                    } else {
                        sb.append("  * ").append(item).append("\n");
                    }
                }
            } else if (("cos".equalsIgnoreCase(k) || "existingCos".equalsIgnoreCase(k)) && v instanceof List<?> list && !list.isEmpty()) {
                sb.append("\n[MỤC TIÊU HỌC PHẦN (CO) THAM CHIẾU HIỆN CÓ]:\n");
                for (Object item : list) {
                    if (item instanceof Map<?, ?> map) {
                        Object codeObj = map.get("code");
                        Object domainObj = map.get("domain");
                        Object contentObj = map.get("content");
                        String code = codeObj != null ? String.valueOf(codeObj) : "CO";
                        String domain = domainObj != null ? String.valueOf(domainObj) : "KNOWLEDGE";
                        String content = contentObj != null ? String.valueOf(contentObj) : "";
                        sb.append("  * ").append(code).append(" (").append(domain).append("): ").append(content).append("\n");
                    } else {
                        sb.append("  * ").append(item).append("\n");
                    }
                }
            } else if (("clos".equalsIgnoreCase(k) || "existingClos".equalsIgnoreCase(k)) && v instanceof List<?> list && !list.isEmpty()) {
                sb.append("\n[CHUẨN ĐẦU RA HỌC PHẦN (CLO) THAM CHIẾU HIỆN CÓ]:\n");
                for (Object item : list) {
                    if (item instanceof Map<?, ?> map) {
                        Object codeObj = map.get("code");
                        Object bloomObj = map.get("bloomLevel");
                        Object contentObj = map.get("content");
                        String code = codeObj != null ? String.valueOf(codeObj) : "CLO";
                        String bloom = bloomObj != null ? String.valueOf(bloomObj) : "3";
                        String content = contentObj != null ? String.valueOf(contentObj) : "";
                        sb.append("  * ").append(code).append(" (Bloom ").append(bloom).append("): ").append(content).append("\n");
                    } else {
                        sb.append("  * ").append(item).append("\n");
                    }
                }
            } else if (("matrixMappings".equalsIgnoreCase(k) || "matrix".equalsIgnoreCase(k)) && v instanceof Map<?, ?> map && !map.isEmpty()) {
                sb.append("\n[MA TRẬN LIÊN KẾT THAM CHIẾU HIỆN CÓ]:\n");
                map.forEach((poCode, pis) -> sb.append("  * ").append(poCode).append(" -> ").append(pis).append("\n"));
            } else {
                String strVal = v.toString().trim();
                if (!strVal.isEmpty() && !strVal.equals("{}") && !strVal.equals("[]")) {
                    sb.append("- ").append(k).append(": ").append(strVal).append("\n");
                }
            }
        });
    }

    private String resolvePromptCode(String contentType) {
        if (contentType == null) return "DEFAULT";
        return switch (contentType.toUpperCase()) {
            case "PO", "PEO", "PEOS", "MUC_TIEU" -> "PEO";
            case "CO", "COS", "MUC_TIEU_HOC_PHAN" -> "CO";
            case "CLO", "CLOS", "CHUAN_DAU_RA_HOC_PHAN", "OUTCOME" -> "CLO";
            case "PLO" -> "PLO";
            case "S5_ALL", "STEP5_ALL", "SYLLABUS_ALL" -> "S5_ALL";
            case "CLO_PLO_MATRIX", "CLO_PI_MATRIX" -> "CLO_PLO_MATRIX";
            case "SYLLABUS", "OUTLINE" -> "SYLLABUS";
            case "COURSE_DESCRIPTION", "DESCRIPTION" -> "COURSE_DESCRIPTION";
            case "PREREQUISITES" -> "PREREQUISITES";
            case "ASSESSMENT" -> "ASSESSMENT";
            case "MATERIAL", "MATERIALS", "HOC_LIEU", "GIAO_TRINH", "RAG_MATERIAL" -> "MATERIAL";
            case "FACILITIES", "FACILITIES_REQUIREMENTS", "CO_SO_VAT_CHAT" -> "FACILITIES";
            case "SURVEY_QUESTIONS", "SURVEY", "KHAO_SAT", "KHAO_SAT_CAU_HOI", "S1_ALL", "STEP1_ALL" -> "SURVEY_QUESTIONS";
            case "PO_PI_MATRIX", "MATRIX", "MATRIX_PO_PI" -> "PO_PI_MATRIX";
            case "S2_ALL", "PO_PLO_MATRIX", "STEP2_ALL" -> "S2_ALL";
            default -> "DEFAULT";
        };
    }

    private String getPromptTemplateContent(String code) {
        String defaultFallback = DEFAULT_PROMPTS.getOrDefault(code, DEFAULT_PROMPTS.get("DEFAULT"));
        if (templateRepository != null) {
            try {
                var opt = templateRepository.findByCodeAndActiveTrueAndDeletedFalse(code.toUpperCase());
                if (opt.isPresent() && opt.get().getTemplateContent() != null && !opt.get().getTemplateContent().trim().isEmpty()) {
                    String dbContent = opt.get().getTemplateContent().trim();
                    if (dbContent.contains("<ul>") || dbContent.contains("<li>") || dbContent.contains("<h4>") || dbContent.contains("<table>")) {
                        log.info("[AI-PROMPT] Template DB của mã '{}' là định dạng HTML cũ, ưu tiên cấu hình chuẩn JSON", code);
                        return defaultFallback;
                    }
                    return dbContent;
                }
            } catch (Exception e) {
                log.warn("[AI-PROMPT] Lỗi lấy prompt từ DB cho code='{}': {}", code, e.getMessage());
            }
        }
        return defaultFallback;
    }
}
