package edu.timeless.domain;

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
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "AuditLogs")
@Getter
@Setter
@NoArgsConstructor
public class AuditLog {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "AuditLogId")
    private Long auditLogId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "AccountId")
    private Account account;

    @Column(name = "Path", nullable = false, length = 300)
    private String path;

    @Column(name = "HttpMethod", nullable = false, length = 10)
    private String httpMethod;

    @Column(name = "Action", nullable = false, length = 100)
    private String action;

    @Column(name = "Result", nullable = false, length = 16)
    private String result;

    @Column(name = "CreatedAt", nullable = false)
    private LocalDateTime createdAt;
}
