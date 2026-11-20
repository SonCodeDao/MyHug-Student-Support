package edu.myhug.academic.domain;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;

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
