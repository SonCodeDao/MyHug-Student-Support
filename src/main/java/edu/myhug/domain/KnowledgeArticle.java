package edu.myhug.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(
        name = "KnowledgeArticles",
        uniqueConstraints = @UniqueConstraint(columnNames = {"Slug", "VersionNo"}))
@Getter
@Setter
@NoArgsConstructor
public class KnowledgeArticle {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ArticleId")
    private Long articleId;

    @Column(name = "Slug", nullable = false, length = 100)
    private String slug;

    @Column(name = "Title", nullable = false, length = 180)
    private String title;

    @Column(name = "Topic", nullable = false, length = 80)
    private String topic;

    @Lob
    @Column(name = "Body", nullable = false, columnDefinition = "nvarchar(max)")
    private String body;

    @Column(name = "SourceLabel", nullable = false, length = 200)
    private String sourceLabel;

    @Column(name = "SourceUrl", length = 300)
    private String sourceUrl;

    @Column(name = "VersionNo", nullable = false)
    private int versionNo = 1;

    @Column(name = "EffectiveFrom", nullable = false)
    private LocalDate effectiveFrom;

    @Column(name = "EffectiveTo")
    private LocalDate effectiveTo;

    @Column(name = "Status", nullable = false, length = 20)
    private String status = "PUBLISHED";

    @Column(name = "UpdatedAt", nullable = false)
    private LocalDateTime updatedAt;
}
