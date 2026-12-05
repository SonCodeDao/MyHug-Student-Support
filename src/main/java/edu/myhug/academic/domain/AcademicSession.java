package edu.myhug.academic.domain;

import jakarta.persistence.*;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "AcademicSessions")
@Getter
@Setter
@NoArgsConstructor
public class AcademicSession {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "SessionId", nullable = true)
    private Long sessionId;

    @Column(name = "ClassName", nullable = true, length = 30)
    private String className;

    @Column(name = "CourseCode", nullable = true, length = 20)
    private String courseCode;

    @Column(name = "TermId", nullable = true, length = 20)
    private String termId;

    @Column(name = "CampusId", nullable = true, length = 20)
    private String campusId;

    @Column(name = "StartsAt", nullable = true)
    private LocalDateTime startsAt;

    @Column(name = "EndsAt", nullable = true)
    private LocalDateTime endsAt;

    @Column(name = "Room", nullable = true, length = 60)
    private String room;

    @Column(name = "Lecturer", nullable = true, length = 120)
    private String lecturer;

    @Column(name = "LecturerAccountId")
    private Long lecturerAccountId;

    @Column(name = "Status", nullable = false, length = 20)
    private String status = "SCHEDULED";
}
