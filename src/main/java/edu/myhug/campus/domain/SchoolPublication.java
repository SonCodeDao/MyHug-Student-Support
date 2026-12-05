package edu.myhug.campus.domain;

import jakarta.persistence.*;

import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "SchoolPublications")
@Getter
@Setter
@NoArgsConstructor
public class SchoolPublication {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "PublicationId")
    private Long publicationId;

    @Column(name = "Kind", length = 20)
    private String kind;

    @Column(name = "Slug", length = 100)
    private String slug;

    @Column(name = "Title", length = 180)
    private String title;

    @Column(name = "Category", length = 80)
    private String category;

    @Column(name = "Summary", length = 500)
    private String summary;

    @Lob
    @Column(name = "Body", columnDefinition = "nvarchar(max)")
    private String body;

    @Column(name = "Status", length = 20)
    private String status;

    @Column(name = "CampusId", length = 20)
    private String campusId;

    @Column(name = "Owner", length = 120)
    private String owner;

    @Column(name = "PublishedAt")
    private LocalDateTime publishedAt;

    @Column(name = "UpdatedAt")
    private LocalDateTime updatedAt;

    @Column(name = "StartsAt")
    private LocalDateTime startsAt;

    @Column(name = "EndsAt")
    private LocalDateTime endsAt;

    @Column(name = "Deadline")
    private LocalDateTime deadline;

    @Column(name = "Capacity")
    private Integer capacity;

    @Column(name = "PlaceId", length = 40)
    private String placeId;

    @Column(name = "Format", length = 20)
    private String format;

    @Column(name = "ExternalUrl", length = 300)
    private String externalUrl;

    @Column(name = "CourseCode", length = 20)
    private String courseCode;

    @Column(name = "Phase", length = 20)
    private String phase;

    @Column(name = "Progress")
    private Integer progress;
}
