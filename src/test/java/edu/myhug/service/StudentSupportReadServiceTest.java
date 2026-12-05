package edu.myhug.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import edu.myhug.academic.service.SchoolQuestionPolicy.Intent;
import edu.myhug.domain.*;
import edu.myhug.repository.*;
import edu.myhug.web.SessionUser;

import org.junit.jupiter.api.*;

import java.util.*;

class StudentSupportReadServiceTest {
    final StudentApplicationRepository applications = mock(StudentApplicationRepository.class);
    final ProcedureDefinitionRepository definitions = mock(ProcedureDefinitionRepository.class);
    final StudentSupportReadService service =
            new StudentSupportReadService(
                    applications, definitions, mock(edu.myhug.repository.AccountRepository.class));
    final SessionUser user = new SessionUser(1L, "demo", "Demo", "STUDENT", "cs1");

    @BeforeEach
    void setup() {
        var p = new ProcedureDefinition();
        p.setProcedureId("confirmation");
        p.setTitle("Giấy xác nhận sinh viên");
        p.setCategory("Học vụ");
        p.setRequirements("Thẻ sinh viên; đơn đề nghị");
        p.setDepartment("Phòng đào tạo");
        p.setActive(true);
        p.setProcessingDays(3);
        when(definitions.findAll()).thenReturn(List.of(p));
    }

    StudentApplication app(long id, long owner, String status) {
        var a = new StudentApplication();
        a.setApplicationId(id);
        a.setStudentId(owner);
        a.setReference("HS-DEMO-" + id);
        a.setProcedureId("confirmation");
        a.setStatus(status);
        a.setResultNote("Cần bổ sung giấy tờ có chữ ký");
        return a;
    }

    @Test
    void onlyOwnedApplicationsCanAppearAndOnlyApprovedOnesHaveDownloads() {
        when(applications.findByStudentIdOrderByUpdatedAtDesc(1L))
                .thenReturn(
                        List.of(
                                app(1, 1, "NEEDS_INFO"),
                                app(2, 1, "APPROVED"),
                                app(99, 2, "APPROVED")));
        var reply = service.answer(Intent.APPLICATIONS, user, "Hồ sơ của tui tới đâu rồi");
        assertTrue(reply.text().contains("Cần bổ sung"));
        assertFalse(reply.text().contains("HS-DEMO-99"));
        assertTrue(
                reply.links().stream()
                        .anyMatch(s -> s.url().equals("/student/applications/2/result.pdf")));
        assertFalse(
                reply.links().stream()
                        .anyMatch(
                                s ->
                                        s.url().equals("/student/applications/1/result.pdf")
                                                || s.url().contains("99")));
        verify(applications).findByStudentIdOrderByUpdatedAtDesc(1L);
    }

    @Test
    void downloadRequestDoesNotInventAResultForPendingApplications() {
        when(applications.findByStudentIdOrderByUpdatedAtDesc(1L))
                .thenReturn(List.of(app(1, 1, "REVIEWING")));
        var reply = service.answer(Intent.APPLICATIONS, user, "Tải kết quả PDF");
        assertTrue(reply.text().contains("chưa có kết quả"));
        assertTrue(reply.links().stream().noneMatch(s -> s.url().endsWith(".pdf")));
    }

    @Test
    void needsInformationIsNotHiddenBehindMoreRecentDrafts() {
        when(applications.findByStudentIdOrderByUpdatedAtDesc(1L))
                .thenReturn(
                        List.of(
                                app(1, 1, "DRAFT"),
                                app(2, 1, "DRAFT"),
                                app(3, 1, "APPROVED"),
                                app(4, 1, "NEEDS_INFO")));
        var reply = service.answer(Intent.APPLICATIONS, user, "Có cần bổ sung gì không");
        assertTrue(reply.text().contains("HS-DEMO-4"));
        assertEquals("/student/applications/4", reply.links().get(0).url());
    }

    @Test
    void specificReferenceIsLookedUpWithinTheSessionAccount() {
        when(applications.findByStudentIdOrderByUpdatedAtDesc(1L))
                .thenReturn(List.of(app(1, 1, "DRAFT")));
        assertTrue(
                service.answer(Intent.APPLICATIONS, user, "Kiểm tra HS-DEMO-99")
                        .text()
                        .contains("Chưa tìm thấy"));
        verify(applications, never()).findById(any());
    }

    @Test
    void procedureLinksOpenTheRealCatalogWithoutCreatingADraft() {
        var r = service.answer(Intent.PROCEDURES, user, "Xin giấy xác nhận sinh viên");
        assertTrue(r.text().contains("3 ngày làm việc"));
        assertTrue(r.links().get(0).url().startsWith("/student/procedures?q="));
        verifyNoInteractions(applications);
    }

    @Test
    void nonStudentCannotReadPrivateApplications() {
        assertTrue(
                service.answer(
                                Intent.APPLICATIONS,
                                new SessionUser(2L, "staff", "Staff", "STAFF", "cs1"),
                                "Hồ sơ")
                        .links()
                        .isEmpty());
        verifyNoInteractions(applications);
    }
}
