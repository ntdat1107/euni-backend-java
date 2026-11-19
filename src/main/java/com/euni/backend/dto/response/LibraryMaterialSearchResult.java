package com.euni.backend.dto.response;

public interface LibraryMaterialSearchResult {
    Long getId();
    String getBookCode();
    String getTitle();
    String getAuthor();
    String getPublisher();
    String getPublishYear();
    String getMajor();
    String getSpecialization();
    String getShelfCode();
    String getDdcCode();
    String getDescription();
    String getSubjects();
    String getLanguage();
    Boolean getHasOnlineEnrichment();
    Double getSimilarityScore();
}
