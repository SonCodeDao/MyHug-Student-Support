package edu.myhug.domain;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "StudentApplications")
@Getter
@Setter
public class StudentApplication {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  @Column(name = "ApplicationId")
  private Long applicationId;

  @Column(name = "Reference", length = 40)
  private String reference;

  public String getDisplayReference() {
    return applicationId == null ? reference : "HS-" + applicationId;
  }

  @Column(name = "StudentId")
  private Long studentId;

  @Column(name = "CampusId", length = 20)
  private String campusId;

  @Column(name = "ProcedureId", length = 40)
  private String procedureId;

  @Column(name = "Purpose", length = 2000)
  private String purpose;

  @Column(name = "Details", length = 2000)
  private String details;

  @Column(name = "Delivery", length = 20)
  private String delivery;

  @Column(name = "Status", length = 24)
  private String status;

  @Column(name = "AssigneeId")
  private Long assigneeId;

  @Column(name = "PendingAssigneeId")
  private Long pendingAssigneeId;

  @Column(name = "HandoffDueAt")
  private LocalDateTime handoffDueAt;

  @Column(name = "AssignedAt")
  private LocalDateTime assignedAt;

  @Column(name = "DecisionById")
  private Long decisionById;

  @Column(name = "DecisionAt")
  private LocalDateTime decisionAt;

  @Column(name = "ResultNote", length = 2000)
  private String resultNote;

  @Column(name = "CreatedAt")
  private LocalDateTime createdAt;

  @Column(name = "UpdatedAt")
  private LocalDateTime updatedAt;

  @Column(name = "SubmittedAt")
  private LocalDateTime submittedAt;

  @Column(name = "DueAt")
  private LocalDateTime dueAt;

  @Column(name = "InformationRequestedAt")
  private LocalDateTime informationRequestedAt;

  @Column(name = "CounterIntake")
  private Boolean counterIntake;

  @Column(name = "DecisionRequested")
  private Boolean decisionRequested;

  @Column(name = "DeliveredAt")
  private LocalDateTime deliveredAt;

  @Column(name = "RoutingDepartment", length = 120)
  private String routingDepartment;

  @Column(name = "PendingDepartment", length = 120)
  private String pendingDepartment;

  @Column(name = "ReviewerOverrideId")
  private Long reviewerOverrideId;

  @Column(name = "RecusedReviewerId")
  private Long recusedReviewerId;

  @Column(name = "CorrectionReason", length = 1000)
  private String correctionReason;

  @Column(name = "CorrectionVersion")
  private Integer correctionVersion;

  @Version
  @Column(name = "Version")
  private Long version;

  @Column(name = "FormData", length = 4000)
  private String formData;
}
