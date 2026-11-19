package com.euni.backend.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RagMaterialRecommendResponse {
    private Long id;
    private String bookCode;
    private String title;
    private String author;
    private String publisher;
    private String publishYear;
    private String shelfCode;
    private String ddcCode;
    private String description;
    private List<String> subjects;
    private String suggestedRole; // "main" | "reference"
    private Double similarityScore;
    private String relevanceReason;
    private String libraryLocation;
}
