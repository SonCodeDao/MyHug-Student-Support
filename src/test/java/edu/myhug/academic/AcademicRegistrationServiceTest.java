package edu.myhug.academic;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import edu.myhug.academic.domain.*;
import edu.myhug.academic.repository.*;
import edu.myhug.academic.service.*;
import edu.myhug.repository.AccountRepository;
import edu.myhug.repository.NotificationRepository;
import edu.myhug.web.SessionUser;

import org.junit.jupiter.api.Test;

import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

class AcademicRegistrationServiceTest {
    @Test
    void registersOnlyAfterCheckingSeatAndDuplicateRules() {
        var f = new Fixture();
        f.service.register("SPR-WEB101-CS1-1", f.studentUser);
        verify(f.registrations)
                .save(
                        argThat(
                                r ->
                                        r.getStudentCode().equals("SV000012")
                                                && r.getSectionCode().equals("SPR-WEB101-CS1-1")
                                                && r.getStatus().equals("ENROLLED")));
    }

    @Test
    void rejectsAClassThatOverlapsAnExistingRegistration() {
        var f = new Fixture();
        var existing = new AcademicCourseRegistration();
        existing.setRegistrationId(4L);
        existing.setStudentCode("SV000012");
        existing.setSectionCode("SPR-GEN101-CS1-1");
        existing.setStatus("ENROLLED");
        var otherCourse = f.course("GEN101", null);
        var existingSection =
                f.section("SPR-GEN101-CS1-1", "GEN101", LocalTime.of(9, 30), LocalTime.of(11, 30));
        when(f.courses.findById("GEN101")).thenReturn(Optional.of(otherCourse));
        when(f.sections.findById(existing.getSectionCode()))
                .thenReturn(Optional.of(existingSection));
        when(f.registrations.findByStudentCodeAndTermIdAndStatusOrderByCreatedAtAsc(
                        "SV000012", "2027-SPRING", "ENROLLED"))
                .thenReturn(List.of(existing));
        assertThrows(
                IllegalArgumentException.class,
                () -> f.service.register("SPR-WEB101-CS1-1", f.studentUser));
        verify(f.registrations, never()).save(any());
    }

    private static class Fixture {
        final AcademicStudentRepository students = mock(AcademicStudentRepository.class);
        final AcademicCourseRepository courses = mock(AcademicCourseRepository.class);
        final AcademicTermRepository terms = mock(AcademicTermRepository.class);
        final AcademicEnrollmentRepository grades = mock(AcademicEnrollmentRepository.class);
        final AcademicSectionRepository sections = mock(AcademicSectionRepository.class);
        final AcademicCourseRegistrationRepository registrations =
                mock(AcademicCourseRegistrationRepository.class);
        final AcademicScheduleChangeRepository changes =
                mock(AcademicScheduleChangeRepository.class);
        final GradeCalculator calculator = new GradeCalculator();
        final AccountRepository accounts = mock(AccountRepository.class);
        final NotificationRepository notifications = mock(NotificationRepository.class);
        final AcademicRegistrationService service =
                new AcademicRegistrationService(
                        students,
                        courses,
                        terms,
                        grades,
                        sections,
                        registrations,
                        changes,
                        calculator,
                        accounts,
                        notifications);
        final SessionUser studentUser =
                new SessionUser(12L, "student", "Student", "STUDENT", "cs1");

        Fixture() {
            var student = new AcademicStudent();
            student.setAccountId(12L);
            student.setStudentCode("SV000012");
            student.setCampusId("cs1");
            student.setProgramId("WEB");
            when(students.findByAccountId(12L)).thenReturn(Optional.of(student));
            var term = new AcademicTerm();
            term.setTermId("2027-SPRING");
            term.setStatus("REGISTRATION");
            when(terms.findAllByOrderByStartsOnDesc()).thenReturn(List.of(term));
            when(sections.findById("SPR-WEB101-CS1-1"))
                    .thenReturn(
                            Optional.of(
                                    section(
                                            "SPR-WEB101-CS1-1",
                                            "WEB101",
                                            LocalTime.of(9, 0),
                                            LocalTime.of(11, 0))));
            when(courses.findById("WEB101")).thenReturn(Optional.of(course("WEB101", null)));
            when(registrations.findByStudentCodeAndTermIdAndStatusOrderByCreatedAtAsc(
                            "SV000012", "2027-SPRING", "ENROLLED"))
                    .thenReturn(List.of());
            when(registrations.countBySectionCodeAndStatus(any(), eq("ENROLLED"))).thenReturn(0L);
            when(grades.findByStudentCodeOrderByTermIdDescCourseCodeAscAttemptDesc("SV000012"))
                    .thenReturn(List.of());
        }

        AcademicSection section(String code, String course, LocalTime start, LocalTime end) {
            var section = new AcademicSection();
            section.setSectionCode(code);
            section.setCourseCode(course);
            section.setTermId("2027-SPRING");
            section.setCampusId("cs1");
            section.setDayOfWeek(1);
            section.setStartsAt(start);
            section.setEndsAt(end);
            section.setCapacity(30);
            section.setActive(true);
            return section;
        }

        AcademicCourse course(String code, String prerequisite) {
            var course = new AcademicCourse();
            course.setCourseCode(code);
            course.setProgramId("WEB");
            course.setPrerequisiteCode(prerequisite);
            course.setCredits(3);
            return course;
        }
    }
}
