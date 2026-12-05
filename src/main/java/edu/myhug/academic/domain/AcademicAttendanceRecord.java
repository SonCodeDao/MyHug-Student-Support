package edu.myhug.academic.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(
        name = "AcademicAttendanceRecords",
        uniqueConstraints = @UniqueConstraint(columnNames = {"SessionId", "StudentCode"}))
@Getter
@Setter
@NoArgsConstructor
public class AcademicAttendanceRecord {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "AttendanceId")
    private Long attendanceId;

    @Column(name = "SessionId", nullable = false)
    private Long sessionId;

    @Column(name = "StudentCode", nullable = false, length = 30)
    private String studentCode;

    @Column(name = "Status", nullable = false, length = 16)
    private String status;

    @Column(name = "Note", length = 300)
    private String note;

    @Column(name = "RecordedAt", nullable = false)
    private LocalDateTime recordedAt;

    @Column(name = "RecordedByAccountId", nullable = false)
    private Long recordedByAccountId;
}
