package edu.timeless.domain;

import java.time.LocalDate;
import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "QueueTickets")
@Getter
@Setter
@NoArgsConstructor
public class QueueTicket {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "TicketId")
    private Long ticketId;

    @Column(name = "TicketNumber", nullable = false, unique = true, length = 24)
    private String ticketNumber;

    @Column(name = "AccessTokenHash", length = 64)
    private String accessTokenHash;

    @Transient
    private String accessToken;

    @Column(name = "QueueNumber", nullable = false)
    private int queueNumber;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "StudentAccountId")
    private Account student;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "CaseId")
    private SupportCase supportCase;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "CampusId", nullable = false)
    private Campus campus;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ServiceId", nullable = false)
    private CampusService service;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "CounterId")
    private Counter counter;

    @Column(name = "FullName", nullable = false, length = 120)
    private String fullName;

    @Column(name = "StudentId", nullable = false, length = 30)
    private String studentId;

    @Column(name = "BirthYear", nullable = false)
    private short birthYear;

    @Column(name = "Phone", nullable = false, length = 20)
    private String phone;

    @Column(name = "QueueDate", nullable = false)
    private LocalDate queueDate;

    @Column(name = "Status", nullable = false, length = 20)
    private String status = "WAITING";

    @Column(name = "IssuedAt", nullable = false)
    private LocalDateTime issuedAt;

    @Column(name = "CalledAt")
    private LocalDateTime calledAt;

    @Column(name = "StartedAt")
    private LocalDateTime startedAt;

    @Column(name = "CompletedAt")
    private LocalDateTime completedAt;
}
