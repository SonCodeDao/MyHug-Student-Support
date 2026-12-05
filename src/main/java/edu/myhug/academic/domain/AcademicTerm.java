package edu.myhug.academic.domain;

import jakarta.persistence.*;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;

@Entity
@Table(name = "AcademicTerms")
@Getter
@Setter
@NoArgsConstructor
public class AcademicTerm {
    @Id
    @Column(name = "TermId", nullable = true, length = 20)
    private String termId;

    @Column(name = "Name", nullable = true, length = 100)
    private String name;

    @Column(name = "StartsOn", nullable = true)
    private LocalDate startsOn;

    @Column(name = "EndsOn", nullable = true)
    private LocalDate endsOn;

    @Column(name = "Status", nullable = true, length = 20)
    private String status;
}
