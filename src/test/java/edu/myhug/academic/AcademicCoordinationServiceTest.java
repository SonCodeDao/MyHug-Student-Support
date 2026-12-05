package edu.myhug.academic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import edu.myhug.academic.domain.AcademicAttendanceRecord;
import edu.myhug.academic.domain.AcademicEnrollment;
import edu.myhug.academic.domain.AcademicSession;
import edu.myhug.academic.domain.AcademicStudent;
import edu.myhug.academic.repository.AcademicAttendanceRecordRepository;
import edu.myhug.academic.repository.AcademicCourseRepository;
import edu.myhug.academic.repository.AcademicEnrollmentRepository;
import edu.myhug.academic.repository.AcademicSessionRepository;
import edu.myhug.academic.repository.AcademicStudentRepository;
import edu.myhug.academic.repository.AcademicTermRepository;
import edu.myhug.academic.service.AcademicCoordinationService;
import edu.myhug.campus.repository.CampusRoomRepository;
import edu.myhug.domain.Account;
import edu.myhug.repository.AccountRepository;
import edu.myhug.repository.CampusRepository;
import edu.myhug.repository.NotificationRepository;
import edu.myhug.web.SessionUser;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

class AcademicCoordinationServiceTest {
    private final AcademicSessionRepository sessions = mock(AcademicSessionRepository.class);
    private final AcademicAttendanceRecordRepository records =
            mock(AcademicAttendanceRecordRepository.class);
    private final AcademicStudentRepository students = mock(AcademicStudentRepository.class);
    private final AcademicCourseRepository courses = mock(AcademicCourseRepository.class);
    private final AcademicTermRepository terms = mock(AcademicTermRepository.class);
    private final AcademicEnrollmentRepository enrollments =
            mock(AcademicEnrollmentRepository.class);
    private final AccountRepository accounts = mock(AccountRepository.class);
    private final CampusRepository campuses = mock(CampusRepository.class);
    private final CampusRoomRepository rooms = mock(CampusRoomRepository.class);
    private final NotificationRepository notifications = mock(NotificationRepository.class);

    private AcademicCoordinationService service;
    private AcademicSession session;
    private AcademicStudent firstStudent;
    private AcademicStudent secondStudent;
    private AcademicEnrollment firstEnrollment;
    private AcademicEnrollment secondEnrollment;
    private final Map<String, AcademicAttendanceRecord> stored = new HashMap<>();

    @BeforeEach
    void setUp() {
        service =
                new AcademicCoordinationService(
                        sessions,
                        records,
                        students,
                        courses,
                        terms,
                        enrollments,
                        accounts,
                        campuses,
                        rooms,
                        notifications);
        session = new AcademicSession();
        session.setSessionId(41L);
        session.setClassName("WEB26-CS1");
        session.setCampusId("cs1");
        session.setCourseCode("JAV203");
        session.setTermId("2026-FALL");
        session.setLecturerAccountId(12L);
        session.setStartsAt(LocalDateTime.now().plusDays(1));
        session.setEndsAt(session.getStartsAt().plusHours(2));

        firstStudent = student("SV20260001", 1L);
        secondStudent = student("SV20260002", 2L);
        firstEnrollment = enrollment(firstStudent.getStudentCode());
        secondEnrollment = enrollment(secondStudent.getStudentCode());
        when(sessions.findById(41L)).thenReturn(Optional.of(session));
        when(students.findByClassNameAndCampusIdOrderByStudentCodeAsc("WEB26-CS1", "cs1"))
                .thenReturn(List.of(firstStudent, secondStudent));
        when(enrollments.findByStudentCodeOrderByTermIdDescCourseCodeAscAttemptDesc(
                        firstStudent.getStudentCode()))
                .thenReturn(List.of(firstEnrollment));
        when(enrollments.findByStudentCodeOrderByTermIdDescCourseCodeAscAttemptDesc(
                        secondStudent.getStudentCode()))
                .thenReturn(List.of(secondEnrollment));
        when(records.findBySessionIdAndStudentCode(41L, firstStudent.getStudentCode()))
                .thenAnswer(
                        invocation ->
                                Optional.ofNullable(stored.get(firstStudent.getStudentCode())));
        when(records.findBySessionIdAndStudentCode(41L, secondStudent.getStudentCode()))
                .thenAnswer(
                        invocation ->
                                Optional.ofNullable(stored.get(secondStudent.getStudentCode())));
        when(records.save(any(AcademicAttendanceRecord.class)))
                .thenAnswer(
                        invocation -> {
                            AcademicAttendanceRecord record = invocation.getArgument(0);
                            stored.put(record.getStudentCode(), record);
                            return record;
                        });
        when(accounts.findById(1L)).thenReturn(Optional.of(account(1L)));
        when(accounts.findById(2L)).thenReturn(Optional.of(account(2L)));
        when(notifications.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void savesAndEditsPerStudentPresentAndAbsentWithoutDoubleCounting() {
        SessionUser lecturer =
                new SessionUser(12L, "demo.lecturer", "Giảng viên", "LECTURER", "cs1");
        service.saveAttendance(
                lecturer,
                41L,
                Map.of(
                        "status_SV20260001", "PRESENT",
                        "status_SV20260002", "ABSENT"));

        assertEquals(1, firstEnrollment.getSessionsHeld());
        assertEquals(1, firstEnrollment.getSessionsAttended());
        assertEquals(0, firstEnrollment.getSessionsAbsent());
        assertEquals(100, firstEnrollment.getAttendance().intValue());
        assertEquals(1, secondEnrollment.getSessionsHeld());
        assertEquals(0, secondEnrollment.getSessionsAttended());
        assertEquals(1, secondEnrollment.getSessionsAbsent());
        assertEquals(2, stored.size());

        service.saveAttendance(
                lecturer,
                41L,
                Map.of(
                        "status_SV20260001", "ABSENT",
                        "status_SV20260002", "PRESENT"));

        assertEquals(1, firstEnrollment.getSessionsHeld());
        assertEquals(0, firstEnrollment.getSessionsAttended());
        assertEquals(1, firstEnrollment.getSessionsAbsent());
        assertEquals(0, firstEnrollment.getAttendance().intValue());
        assertEquals(1, secondEnrollment.getSessionsHeld());
        assertEquals(1, secondEnrollment.getSessionsAttended());
        assertEquals(0, secondEnrollment.getSessionsAbsent());
        assertEquals(100, secondEnrollment.getAttendance().intValue());
        assertEquals("PRESENT", stored.get(secondStudent.getStudentCode()).getStatus());
    }

    private AcademicStudent student(String code, Long accountId) {
        AcademicStudent student = new AcademicStudent();
        student.setStudentCode(code);
        student.setAccountId(accountId);
        student.setFullName(code);
        student.setClassName("WEB26-CS1");
        student.setCampusId("cs1");
        return student;
    }

    private AcademicEnrollment enrollment(String studentCode) {
        AcademicEnrollment enrollment = new AcademicEnrollment();
        enrollment.setStudentCode(studentCode);
        enrollment.setTermId("2026-FALL");
        enrollment.setCourseCode("JAV203");
        enrollment.setStatus("IN_PROGRESS");
        enrollment.setAttendance(java.math.BigDecimal.ZERO);
        return enrollment;
    }

    private Account account(Long id) {
        Account account = new Account();
        account.setAccountId(id);
        account.setFullName("Sinh viên");
        account.setEmail("student" + id + "@myhug.example");
        return account;
    }
}
