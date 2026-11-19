package com.euni.backend.repository;

import com.euni.backend.dto.response.LibraryMaterialSearchResult;
import com.euni.backend.entity.LibraryMaterial;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface LibraryMaterialRepository extends JpaRepository<LibraryMaterial, Long> {

    Optional<LibraryMaterial> findByBookCodeAndDeletedFalse(String bookCode);

    @Query(value = """
        SELECT id, book_code AS bookCode, title, author, publisher, publish_year AS publishYear,
               major, specialization, shelf_code AS shelfCode, ddc_code AS ddcCode,
               description, CAST(subjects AS TEXT) AS subjects, language,
               has_online_enrichment AS hasOnlineEnrichment,
               ROUND(CAST(1 - (embedding <=> CAST(:embedding AS vector)) AS NUMERIC), 4) AS similarityScore
        FROM library_materials
        WHERE is_deleted = false AND embedding IS NOT NULL
        ORDER BY embedding <=> CAST(:embedding AS vector)
        LIMIT :limit
        """, nativeQuery = true)
    List<LibraryMaterialSearchResult> searchByVector(
        @Param("embedding") String embedding,
        @Param("limit") int limit
    );

    @Query(value = """
        SELECT id, book_code AS bookCode, title, author, publisher, publish_year AS publishYear,
               major, specialization, shelf_code AS shelfCode, ddc_code AS ddcCode,
               description, CAST(subjects AS TEXT) AS subjects, language,
               has_online_enrichment AS hasOnlineEnrichment,
               ROUND(CAST(1 - (embedding <=> CAST(:embedding AS vector)) AS NUMERIC), 4) AS similarityScore
        FROM library_materials
        WHERE is_deleted = false
          AND embedding IS NOT NULL
          AND (:majorFilter IS NULL OR major ILIKE CONCAT('%', :majorFilter, '%') OR specialization ILIKE CONCAT('%', :majorFilter, '%'))
        ORDER BY embedding <=> CAST(:embedding AS vector)
        LIMIT :limit
        """, nativeQuery = true)
    List<LibraryMaterialSearchResult> searchByVectorAndMajor(
        @Param("embedding") String embedding,
        @Param("majorFilter") String majorFilter,
        @Param("limit") int limit
    );

    @Query(value = """
        SELECT id, book_code AS bookCode, title, author, publisher, publish_year AS publishYear,
               major, specialization, shelf_code AS shelfCode, ddc_code AS ddcCode,
               description, CAST(subjects AS TEXT) AS subjects, language,
               has_online_enrichment AS hasOnlineEnrichment,
               1.0 AS similarityScore
        FROM library_materials
        WHERE is_deleted = false
          AND (
            to_tsvector('simple', title || ' ' || COALESCE(author, '') || ' ' || COALESCE(content_to_embed, '')) @@ plainto_tsquery('simple', :keyword)
            OR title ILIKE CONCAT('%', :keyword, '%')
            OR author ILIKE CONCAT('%', :keyword, '%')
            OR shelf_code ILIKE CONCAT('%', :keyword, '%')
          )
        ORDER BY id ASC
        LIMIT :limit
        """, nativeQuery = true)
    List<LibraryMaterialSearchResult> searchByKeyword(
        @Param("keyword") String keyword,
        @Param("limit") int limit
    );

    @Modifying
    @Query(value = """
        UPDATE library_materials
        SET embedding = CAST(:embedding AS vector), updated_at = CURRENT_TIMESTAMP
        WHERE id = :id
        """, nativeQuery = true)
    void updateEmbedding(@Param("id") Long id, @Param("embedding") String embedding);

    @Query(value = "SELECT COUNT(*) FROM library_materials WHERE is_deleted = false AND embedding IS NOT NULL", nativeQuery = true)
    long countWithEmbeddings();

    @Query(value = "SELECT * FROM library_materials WHERE is_deleted = false AND embedding IS NULL ORDER BY id ASC LIMIT :limit", nativeQuery = true)
    List<LibraryMaterial> findPendingEmbeddingMaterials(@Param("limit") int limit);

    @Query(value = "SELECT COUNT(*) FROM library_materials WHERE is_deleted = false AND embedding IS NULL", nativeQuery = true)
    long countPendingEmbeddings();
}
