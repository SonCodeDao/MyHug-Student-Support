package edu.myhug.academic.domain;

import jakarta.persistence.*;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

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
