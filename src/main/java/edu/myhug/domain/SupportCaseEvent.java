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

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "SupportCaseEvents")
@Getter
@Setter
@NoArgsConstructor
public class SupportCaseEvent {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "EventId")
    private Long eventId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "CaseId", nullable = false)
    private SupportCase supportCase;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ActorAccountId")
    private Account actor;

    @Column(name = "EventType", nullable = false, length = 32)
    private String eventType;

    @Column(name = "FromStatus", length = 24)
    private String fromStatus;

    @Column(name = "ToStatus", length = 24)
    private String toStatus;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "PreviousAssigneeId")
    private Account previousAssignee;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "NewAssigneeId")
    private Account newAssignee;

    @Column(name = "Note", length = 600)
    private String note;

    @Column(name = "CreatedAt", nullable = false)
    private LocalDateTime createdAt;
}
