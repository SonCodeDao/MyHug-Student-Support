package edu.myhug.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "SupportCases")
@Getter
@Setter
@NoArgsConstructor
public class SupportCase {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  @Column(name = "CaseId")
  private Long caseId;

  @Column(name = "CaseNumber", nullable = false, unique = true, length = 24)
  private String caseNumber;

  public String getDisplayNumber() {
    return caseId == null ? caseNumber : "YC-" + caseId;
  }

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "StudentAccountId", nullable = false)
  private Account student;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "AssignedAccountId")
  private Account assignee;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "PendingAssigneeId")
  private Account pendingAssignee;

  @Column(name = "HandoffDueAt")
  private LocalDateTime handoffDueAt;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "CampusId", nullable = false)
  private Campus campus;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "ServiceId", nullable = false)
  private CampusService service;

  @Column(name = "Channel", nullable = false, length = 20)
  private String channel;

  @Column(name = "Subject", nullable = false, length = 180)
  private String subject;

  @Column(name = "Summary", nullable = false, length = 1200)
  private String summary;

  @Column(name = "Status", nullable = false, length = 24)
  private String status = "OPEN";

  @Column(name = "Priority", nullable = false, length = 16)
  private String priority = "NORMAL";

  @Column(name = "SlaDueAt")
  private LocalDateTime slaDueAt;

  @Column(name = "CreatedAt", nullable = false)
  private LocalDateTime createdAt;

  @Column(name = "UpdatedAt", nullable = false)
  private LocalDateTime updatedAt;

  @Column(name = "ClosedAt")
  private LocalDateTime closedAt;
}
