package edu.myhug.academic.domain;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "AcademicCourses")
@Getter
@Setter
@NoArgsConstructor
public class AcademicCourse {
    @Id
    @Column(name = "CourseCode", nullable = true, length = 20)
    private String courseCode;

    @Column(name = "ProgramId", nullable = false, length = 20)
    private String programId;

    @Column(name = "Name", nullable = true, length = 160)
    private String name;

    @Column(name = "Credits", nullable = true)
    private int credits;

    @Column(name = "CourseworkWeight", nullable = true, precision = 4, scale = 2)
    private BigDecimal courseworkWeight;

    @Column(name = "ExamWeight", nullable = true, precision = 4, scale = 2)
    private BigDecimal examWeight;

    @Column(name = "PrerequisiteCode", nullable = false, length = 20)
    private String prerequisiteCode;

    @Column(name = "Description", nullable = true, length = 1200)
    private String description;
}
