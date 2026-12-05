package edu.myhug.academic.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "AcademicCourseRegistrations")
@Getter
@Setter
@NoArgsConstructor
public class AcademicCourseRegistration {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "RegistrationId")
    private Long registrationId;

    @Column(name = "StudentCode", nullable = false, length = 30)
    private String studentCode;

    @Column(name = "TermId", nullable = false, length = 20)
    private String termId;

    @Column(name = "SectionCode", nullable = false, length = 32)
    private String sectionCode;

    @Column(name = "CreatedAt", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "Status", nullable = false, length = 16)
    private String status = "ENROLLED";
}
