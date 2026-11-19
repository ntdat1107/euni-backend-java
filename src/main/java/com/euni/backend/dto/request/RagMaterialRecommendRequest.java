package com.euni.backend.dto.request;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RagMaterialRecommendRequest {
    private String courseName;
    private String courseDescription;
    private List<String> clos;
    @Builder.Default
    private Integer limit = 5;
    private String majorFilter;
    @Builder.Default
    private Boolean requireLibraryOnly = true;
    private String userPrompt;
    private String modelName;
    private Long credentialId;
}
