package edu.myhug.academic.domain;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "AcademicStudents")
@Getter
@Setter
@NoArgsConstructor
public class AcademicStudent {
    @Id
    @Column(name = "StudentCode", nullable = true, length = 30)
    private String studentCode;

    @Column(name = "AccountId", nullable = false)
    private Long accountId;

    @Column(name = "FullName", nullable = true, length = 120)
    private String fullName;

    @Column(name = "CampusId", nullable = true, length = 20)
    private String campusId;

    @Column(name = "ProgramId", nullable = true, length = 20)
    private String programId;

    @Column(name = "ClassName", nullable = true, length = 30)
    private String className;

    @Column(name = "Cohort", nullable = true, length = 30)
    private String cohort;
}
