package edu.myhug.campus;

import jakarta.validation.constraints.*;

import lombok.*;

import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

@Getter
@Setter
public class SchoolPublicationForm {
    @NotBlank
    @Pattern(regexp = "NEWS|EVENT|RESOURCE|ROADMAP")
    private String kind = "NEWS";

    @NotBlank
    @Pattern(regexp = "[a-z0-9][a-z0-9-]{1,89}")
    private String slug;

    @NotBlank
    @Size(max = 180)
    private String title;

    @NotBlank
    @Size(max = 80)
    private String category;

    @NotBlank
    @Size(max = 500)
    private String summary;

    @NotBlank
    @Size(min = 40, max = 16000)
    private String body;

    @Pattern(regexp = "DRAFT|PUBLISHED|ARCHIVED")
    private String status = "DRAFT";

    @Size(max = 20)
    private String campusId;

    @NotBlank
    @Size(max = 120)
    private String owner;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
    private LocalDateTime startsAt;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
    private LocalDateTime endsAt;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
    private LocalDateTime deadline;

    @Min(1)
    @Max(10000)
    private Integer capacity;

    @Size(max = 40)
    private String placeId;

    @Size(max = 20)
    private String format;

    @Size(max = 300)
    private String externalUrl;

    @Size(max = 20)
    private String courseCode;

    @Size(max = 20)
    private String phase;

    @Min(0)
    @Max(100)
    private Integer progress;
}
