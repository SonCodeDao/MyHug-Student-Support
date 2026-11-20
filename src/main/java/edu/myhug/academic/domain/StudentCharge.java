package edu.myhug.academic.domain;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "StudentCharges")
@Getter
@Setter
@NoArgsConstructor
public class StudentCharge {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ChargeId", nullable = true)
    private Long chargeId;

    @Column(name = "StudentCode", nullable = true, length = 30)
    private String studentCode;

    @Column(name = "TermId", nullable = true, length = 20)
    private String termId;

    @Column(name = "Description", nullable = true, length = 200)
    private String description;

    @Column(name = "Amount", nullable = true, precision = 14, scale = 0)
    private BigDecimal amount;

    @Column(name = "PaidAmount", nullable = true, precision = 14, scale = 0)
    private BigDecimal paidAmount;

    @Column(name = "DueOn", nullable = true)
    private LocalDate dueOn;
}
