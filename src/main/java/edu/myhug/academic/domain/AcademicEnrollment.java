package edu.myhug.academic.domain;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "AcademicEnrollments")
@Getter
@Setter
@NoArgsConstructor
public class AcademicEnrollment {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "EnrollmentId", nullable = true)
    private Long enrollmentId;

    @Column(name = "StudentCode", nullable = true, length = 30)
    private String studentCode;

    @Column(name = "TermId", nullable = true, length = 20)
    private String termId;

    @Column(name = "CourseCode", nullable = true, length = 20)
    private String courseCode;

    @Column(name = "Attempt", nullable = true)
    private int attempt;

    @Column(name = "Status", nullable = true, length = 20)
    private String status;

    @Column(name = "CourseworkScore", nullable = false, precision = 4, scale = 2)
    private BigDecimal courseworkScore;

    @Column(name = "ExamScore", nullable = false, precision = 4, scale = 2)
    private BigDecimal examScore;

    @Column(name = "Attendance", nullable = true, precision = 5, scale = 2)
    private BigDecimal attendance;
}
