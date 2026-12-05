package edu.myhug.academic;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import edu.myhug.academic.domain.*;
import edu.myhug.academic.repository.*;
import edu.myhug.academic.service.*;
import edu.myhug.domain.Account;
import edu.myhug.repository.AccountRepository;
import edu.myhug.web.SessionUser;

import org.junit.jupiter.api.Test;

import java.util.*;

class AcademicReadServiceTest {
    final AcademicStudentRepository students = mock(AcademicStudentRepository.class);
    final AcademicCourseRepository courses = mock(AcademicCourseRepository.class);
    final AcademicTermRepository terms = mock(AcademicTermRepository.class);
    final AcademicProgramRepository programs = mock(AcademicProgramRepository.class);
    final AcademicEnrollmentRepository grades = mock(AcademicEnrollmentRepository.class);
    final AcademicSessionRepository sessions = mock(AcademicSessionRepository.class);
    final StudentChargeRepository charges = mock(StudentChargeRepository.class);
    final AccountRepository accounts = mock(AccountRepository.class);
    final AcademicReadService service =
            new AcademicReadService(
                    students,
                    courses,
                    terms,
                    programs,
                    grades,
                    sessions,
                    charges,
                    accounts,
                    new GradeCalculator(),
                    mock(SchoolCatalog.class),
                    mock(edu.myhug.campus.service.SchoolDirectoryService.class));
    final SessionUser user = new SessionUser(1L, "demo", "Demo", "STUDENT", "cs1");

    AcademicReadServiceTest() {
        var a = new Account();
        a.setAccountId(1L);
        a.setRole("STUDENT");
        when(accounts.findById(1L)).thenReturn(Optional.of(a));
        var p = new AcademicStudent();
        p.setAccountId(1L);
        p.setStudentCode("SV20260001");
        p.setProgramId("WEB");
        p.setCampusId("cs1");
        p.setClassName("WEB26-CS1");
        when(students.findByAccountId(1L)).thenReturn(Optional.of(p));
    }

    @Test
    void foreignStudentIdIsRejectedBeforeReadingGrades() {
        assertTrue(
                service.answer(SchoolQuestionPolicy.Intent.GRADES, user, "Bảng điểm SV20260002")
                        .contains("sinh viên khác"));
        verifyNoInteractions(grades, charges, sessions, courses);
        verify(students, never()).findById(anyString());
    }

    @Test
    void snapshotScopesAllPrivateRepositoriesToAuthenticatedStudent() {
        when(courses.findAll()).thenReturn(List.of());
        when(terms.findAllByOrderByStartsOnDesc()).thenReturn(List.of());
        when(grades.findByStudentCodeOrderByTermIdDescCourseCodeAscAttemptDesc("SV20260001"))
                .thenReturn(List.of());
        when(charges.findByStudentCodeOrderByDueOnDesc("SV20260001")).thenReturn(List.of());
        when(sessions.findByClassNameAndCampusIdAndStartsAtBetweenOrderByStartsAtAsc(
                        eq("WEB26-CS1"), eq("cs1"), any(), any()))
                .thenReturn(List.of());
        when(programs.findById("WEB")).thenReturn(Optional.of(new AcademicProgram()));
        when(courses.findByProgramIdOrProgramIdIsNullOrderByCourseCodeAsc("WEB"))
                .thenReturn(List.of());
        assertEquals("SV20260001", service.snapshot(user, "").student().getStudentCode());
        verify(grades).findByStudentCodeOrderByTermIdDescCourseCodeAscAttemptDesc("SV20260001");
        verify(charges).findByStudentCodeOrderByDueOnDesc("SV20260001");
        verify(sessions)
                .findByClassNameAndCampusIdAndStartsAtBetweenOrderByStartsAtAsc(
                        eq("WEB26-CS1"), eq("cs1"), any(), any());
        verify(grades, never()).save(any());
    }

    @Test
    void databaseRoleOverridesForgedStudentSession() {
        var a = new Account();
        a.setAccountId(1L);
        a.setRole("ADMIN");
        when(accounts.findById(1L)).thenReturn(Optional.of(a));
        assertThrows(
                org.springframework.web.server.ResponseStatusException.class,
                () -> service.profile(user));
        verifyNoInteractions(students, grades);
    }

    @Test
    void courseCalculatorCannotUseAnotherProgramsCourse() {
        var c = new AcademicCourse();
        c.setProgramId("ACC");
        when(courses.findById("ACC101")).thenReturn(Optional.of(c));
        assertThrows(IllegalArgumentException.class, () -> service.ownCourse(user, "ACC101"));
        verifyNoInteractions(grades, charges);
    }

    @Test
    void gradeRowsExposeAttendanceRiskAndClearOutcomeColors() {
        var course = new AcademicCourse();
        var inProgress = new AcademicEnrollment();
        inProgress.setStatus("IN_PROGRESS");
        inProgress.setAttendance(new java.math.BigDecimal("76"));
        var risk = new AcademicReadService.GradeRow(inProgress, course, "Kỳ 4", null);
        assertTrue(risk.attendanceAtRisk());
        assertEquals("Đang học", risk.statusLabel());
        assertEquals("academic-status-progress", risk.statusClass());
        var barred = new AcademicEnrollment();
        barred.setStatus("COMPLETED");
        barred.setAttendance(new java.math.BigDecimal("79"));
        var barredRow =
                new AcademicReadService.GradeRow(
                        barred,
                        course,
                        "Kỳ 3",
                        new GradeCalculator()
                                .calculate(
                                        new java.math.BigDecimal("9"),
                                        new java.math.BigDecimal("9"),
                                        new java.math.BigDecimal("79"),
                                        course()));
        assertFalse(barredRow.attendanceAtRisk());
        assertEquals("Cấm thi", barredRow.statusLabel());
        assertEquals("academic-status-failed", barredRow.statusClass());
        var passedEnrollment = new AcademicEnrollment();
        passedEnrollment.setStatus("COMPLETED");
        passedEnrollment.setAttendance(new java.math.BigDecimal("80"));
        var passed =
                new AcademicReadService.GradeRow(
                        passedEnrollment,
                        course,
                        "Kỳ 3",
                        new GradeCalculator()
                                .calculate(
                                        new java.math.BigDecimal("9"),
                                        new java.math.BigDecimal("9"),
                                        new java.math.BigDecimal("80"),
                                        course()));
        assertEquals("Đạt học phần", passed.statusLabel());
        assertEquals("academic-status-passed", passed.statusClass());
    }

    private AcademicCourse course() {
        var c = new AcademicCourse();
        c.setCourseCode("JAV203");
        c.setCredits(4);
        c.setCourseworkWeight(new java.math.BigDecimal("0.4"));
        c.setExamWeight(new java.math.BigDecimal("0.6"));
        return c;
    }
}
