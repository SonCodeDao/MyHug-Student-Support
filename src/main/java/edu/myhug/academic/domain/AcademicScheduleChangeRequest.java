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
@Table(name = "AcademicScheduleChangeRequests")
@Getter
@Setter
@NoArgsConstructor
public class AcademicScheduleChangeRequest {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "RequestId")
    private Long requestId;

    @Column(name = "RegistrationId", nullable = false)
    private Long registrationId;

    @Column(name = "StudentCode", nullable = false, length = 30)
    private String studentCode;

    @Column(name = "FromSectionCode", nullable = false, length = 32)
    private String fromSectionCode;

    @Column(name = "ToSectionCode", nullable = false, length = 32)
    private String toSectionCode;

    @Column(name = "Reason", nullable = false, length = 500)
    private String reason;

    @Column(name = "Status", nullable = false, length = 16)
    private String status = "PENDING";

    @Column(name = "CreatedAt", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "DecidedAt")
    private LocalDateTime decidedAt;

    @Column(name = "ReviewerAccountId")
    private Long reviewerAccountId;

    @Column(name = "DecisionNote", length = 500)
    private String decisionNote;
}
