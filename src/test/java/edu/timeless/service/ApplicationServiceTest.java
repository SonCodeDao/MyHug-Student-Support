package edu.timeless.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.time.LocalDateTime;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import com.fasterxml.jackson.databind.ObjectMapper;
import edu.timeless.domain.*;
import edu.timeless.repository.*;
import edu.timeless.web.PortalText;
import edu.timeless.web.SessionUser;

class ApplicationServiceTest {
    @Test void anotherStudentCannotReadTheApplication() {
        var f = new Fixture();
        assertThrows(IllegalArgumentException.class, () -> f.service.accessible(10L, new SessionUser(2L, "other", "Other student", "STUDENT", "cs1")));
    }
    @Test void staffAtAnotherCampusCannotReadTheApplication() {
        var f = new Fixture();
        assertThrows(IllegalArgumentException.class, () -> f.service.accessible(10L, new SessionUser(3L, "staff", "Staff", "STAFF", "cs2")));
    }
    @Test void submissionRequiresProcedureSpecificFieldsEvenWithAnAttachment() {
        var f = new Fixture(); when(f.attachments.countByApplicationId(10L)).thenReturn(1L);
        assertThrows(IllegalArgumentException.class, () -> f.service.save(10L, "Purpose longer than ten", "Supporting information", "ONLINE", true, Map.of(), f.student));
        verify(f.applications, never()).save(any());
    }
    @Test void anApprovedApplicationCannotBeEdited() {
        var f = new Fixture(); f.item.setStatus("APPROVED");
        assertThrows(IllegalArgumentException.class, () -> f.service.save(10L, "Changed purpose", "Changed information", "ONLINE", false, Map.of(), f.student));
    }
    @Test void aFileWithAPdfExtensionButWrongContentsIsRejected() {
        var f = new Fixture();
        var fake = new MockMultipartFile("file", "document.pdf", "application/pdf", "not a pdf".getBytes());
        assertThrows(IllegalArgumentException.class, () -> f.service.upload(10L, fake, f.student));
        verify(f.attachments, never()).save(any());
    }
    @Test void staffMustClaimBeforeApprovingAndCannotApproveADraft() {
        var f = new Fixture();
        assertThrows(IllegalArgumentException.class, () -> f.service.review(10L, "APPROVED", "All supporting documents checked", f.staff));
        f.item.setStatus("SUBMITTED");
        assertThrows(IllegalArgumentException.class, () -> f.service.review(10L, "APPROVED", "All supporting documents checked", f.staff));
    }
    @Test void internalNoteDoesNotNotifyTheStudent() {
        var f = new Fixture(); f.item.setStatus("REVIEWING");
        f.service.review(10L, "NOTE", "A private note for staff", f.staff);
        var captured = org.mockito.ArgumentCaptor.forClass(ApplicationEvent.class);
        verify(f.events).save(captured.capture()); assertTrue(captured.getValue().isInternal());
        verifyNoInteractions(f.notifications);
    }

    private static class Fixture {
        final StudentApplicationRepository applications = mock(StudentApplicationRepository.class);
        final ProcedureDefinitionRepository procedures = mock(ProcedureDefinitionRepository.class);
        final ApplicationAttachmentRepository attachments = mock(ApplicationAttachmentRepository.class);
        final ApplicationEventRepository events = mock(ApplicationEventRepository.class);
        final AccountRepository accounts = mock(AccountRepository.class);
        final NotificationRepository notifications = mock(NotificationRepository.class);
        final ApplicationService service = new ApplicationService(applications, procedures, attachments, events, accounts, notifications, new PortalText(), new ObjectMapper());
        final SessionUser student = new SessionUser(1L, "student", "Demo Student", "STUDENT", "cs1");
        final SessionUser staff = new SessionUser(3L, "staff", "Demo Staff", "STAFF", "cs1");
        final StudentApplication item = new StudentApplication();
        Fixture() {
            item.setApplicationId(10L); item.setStudentId(1L); item.setCampusId("cs1"); item.setStatus("DRAFT"); item.setProcedureId("test"); item.setCreatedAt(LocalDateTime.now());
            var p = new ProcedureDefinition(); p.setProcedureId("test"); p.setActive(true); p.setFieldsSpec("semester|Semester|text|required");
            when(applications.findById(10L)).thenReturn(Optional.of(item)); when(procedures.findById("test")).thenReturn(Optional.of(p));
            when(accounts.lockByAccountId(1L)).thenReturn(Optional.of(new Account()));
        }
    }
}
