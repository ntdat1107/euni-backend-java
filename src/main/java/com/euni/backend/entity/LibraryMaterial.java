package com.euni.backend.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "library_materials")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class LibraryMaterial extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "book_code", unique = true, length = 50)
    private String bookCode;

    @Column(nullable = false, length = 500)
    private String title;

    @Column(length = 300)
    private String author;

    @Column(length = 300)
    private String publisher;

    @Column(name = "publish_year", length = 20)
    private String publishYear;

    @Column(length = 20)
    private String quantity;

    @Column(length = 50)
    private String price;

    @Column(length = 200)
    private String major;

    @Column(length = 200)
    private String specialization;

    @Column(name = "shelf_code", length = 100)
    private String shelfCode;

    @Column(name = "ddc_code", length = 50)
    private String ddcCode;

    @Column(columnDefinition = "TEXT")
    private String description;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "subjects", columnDefinition = "jsonb")
    private String subjects;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "table_of_contents", columnDefinition = "jsonb")
    private String tableOfContents;

    @Column(name = "content_to_embed", nullable = false, columnDefinition = "TEXT")
    private String contentToEmbed;

    @Column(length = 10)
    @Builder.Default
    private String language = "vi";

    @Column(name = "has_online_enrichment")
    @Builder.Default
    private Boolean hasOnlineEnrichment = false;

    @Column(name = "online_source", length = 100)
    private String onlineSource;
}
