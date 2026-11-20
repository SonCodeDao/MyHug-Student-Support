package edu.myhug.academic.domain;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "AcademicPrograms")
@Getter
@Setter
@NoArgsConstructor
public class AcademicProgram {
    @Id
    @Column(name = "ProgramId", nullable = true, length = 20)
    private String programId;

    @Column(name = "Name", nullable = true, length = 150)
    private String name;

    @Column(name = "Department", nullable = true, length = 100)
    private String department;

    @Column(name = "Description", nullable = true, length = 1200)
    private String description;

    @Column(name = "GraduationCredits", nullable = true)
    private int graduationCredits;
}
