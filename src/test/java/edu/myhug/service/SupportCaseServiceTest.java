package edu.myhug.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import edu.myhug.domain.*;
import edu.myhug.repository.*;
import edu.myhug.web.SessionUser;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.Optional;

class SupportCaseServiceTest {
    @Test
    void supervisorTransferIsLoggedAndNotifiesStudentAndBothStaff() {
        var f = new Fixture();
        var target = f.account(3L, "Receiving Staff", "STAFF", "cs1");
        when(f.accounts.findById(3L)).thenReturn(Optional.of(target));
        when(f.accounts.findById(4L))
                .thenReturn(Optional.of(f.account(4L, "Demo Supervisor", "SUPERVISOR", "cs1")));
        var supervisor = new SessionUser(4L, "supervisor", "Demo Supervisor", "SUPERVISOR", "cs1");
        when(f.accounts.findById(4L))
                .thenReturn(Optional.of(f.account(4L, "Demo Supervisor", "SUPERVISOR", "cs1")));

        f.service.assign(10L, 3L, "Transfer to financial aid team", supervisor);

        assertEquals(3L, f.supportCase.getAssignee().getAccountId());
        verify(f.messages)
                .save(
                        argThat(
                                message ->
                                        "SYSTEM".equals(message.getSenderRole())
                                                && message.getBody().contains("Demo Supervisor")
                                                && message.getBody().contains("Receiving Staff")));
        verify(f.notifications, times(2)).save(any(Notification.class));
    }

    @Test
    void staffCannotReplyToAnotherPersonsAssignedCase() {
        var f = new Fixture();
        f.supportCase.setAssignee(f.account(2L, "Owner", "STAFF", "cs1"));
        when(f.accounts.findById(3L))
                .thenReturn(Optional.of(f.account(3L, "Other", "STAFF", "cs1")));
        var other = new SessionUser(3L, "other", "Other", "STAFF", "cs1");

        assertThrows(
                IllegalArgumentException.class,
                () -> f.service.replyAsStaff(10L, "I will look into this request", other));
        verify(f.messages, never()).save(any(Message.class));
    }

    @Test
    void staffAtAnotherCampusCannotTakeTheCase() {
        var f = new Fixture();
        var other = new SessionUser(3L, "other", "Other", "STAFF", "cs2");
        assertThrows(IllegalArgumentException.class, () -> f.service.threadForStaff(10L, other));
    }

    @Test
    void supervisorCanReopenResolvedCaseWithoutTakingItFromAssignedStaff() {
        var f = new Fixture();
        var assigned = f.account(2L, "Assigned Staff", "STAFF", "cs1");
        f.supportCase.setAssignee(assigned);
        f.supportCase.setStatus("RESOLVED");
        f.supportCase.setClosedAt(LocalDateTime.now().minusMinutes(5));
        var supervisor = new SessionUser(4L, "supervisor", "Demo Supervisor", "SUPERVISOR", "cs1");
        when(f.accounts.findById(4L))
                .thenReturn(Optional.of(f.account(4L, "Demo Supervisor", "SUPERVISOR", "cs1")));

        f.service.updateStatus(10L, "IN_PROGRESS", supervisor);

        assertEquals("IN_PROGRESS", f.supportCase.getStatus());
        assertNull(f.supportCase.getClosedAt());
        assertSame(assigned, f.supportCase.getAssignee());
        verify(f.messages)
                .save(
                        argThat(
                                message ->
                                        "SYSTEM".equals(message.getSenderRole())
                                                && message.getBody().contains("Đang xử lý")));
        verify(f.notifications)
                .save(
                        argThat(
                                notification ->
                                        notification.getAccount().equals(f.student)
                                                && notification.getBody().contains("Đang xử lý")));
    }

    @Test
    void departmentManagerCanApproveAnOutcomeForTheirDepartment() {
        var f = new Fixture();
        var owner = f.account(2L, "Assigned Staff", "STAFF", "cs1");
        var manager = f.account(5L, "Academic Manager", "DEPARTMENT_MANAGER", "cs1");
        manager.setDepartment("Phòng đào tạo");
        f.supportCase.setAssignee(owner);
        f.supportCase.setStatus("APPROVAL_PENDING");
        when(f.accounts.findById(5L)).thenReturn(Optional.of(manager));
        var reviewer =
                new SessionUser(
                        5L,
                        "manager",
                        "Academic Manager",
                        "DEPARTMENT_MANAGER",
                        "cs1",
                        "Phòng đào tạo");

        f.service.reviewResolution(10L, "APPROVE", "Đã kiểm tra kết quả.", reviewer);

        assertEquals("RESOLVED", f.supportCase.getStatus());
        verify(f.caseEvents)
                .save(
                        argThat(
                                event ->
                                        "REVIEW_APPROVED".equals(event.getEventType())
                                                && "APPROVAL_PENDING".equals(event.getFromStatus())
                                                && "RESOLVED".equals(event.getToStatus())));
    }

    @Test
    void departmentManagerCannotReviewAnotherDepartment() {
        var f = new Fixture();
        f.supportCase.setStatus("APPROVAL_PENDING");
        var manager =
                new SessionUser(
                        5L,
                        "manager",
                        "Finance Manager",
                        "DEPARTMENT_MANAGER",
                        "cs1",
                        "Phòng tài chính");

        assertThrows(
                IllegalArgumentException.class,
                () -> f.service.reviewResolution(10L, "APPROVE", "", manager));
        verify(f.caseEvents, never()).save(any(SupportCaseEvent.class));
    }

    @Test
    void processorCannotApproveTheirOwnOutcomeEvenWhenTheyAreAManager() {
        var f = new Fixture();
        var manager = f.account(5L, "Academic Manager", "DEPARTMENT_MANAGER", "cs1");
        manager.setDepartment("Phòng đào tạo");
        f.supportCase.setAssignee(manager);
        f.supportCase.setStatus("APPROVAL_PENDING");
        var reviewer =
                new SessionUser(
                        5L,
                        "manager",
                        "Academic Manager",
                        "DEPARTMENT_MANAGER",
                        "cs1",
                        "Phòng đào tạo");

        assertThrows(
                IllegalArgumentException.class,
                () -> f.service.reviewResolution(10L, "APPROVE", "", reviewer));
        verify(f.caseEvents, never()).save(any(SupportCaseEvent.class));
    }

    private static class Fixture {
        final SupportCaseRepository cases = mock(SupportCaseRepository.class);
        final AccountRepository accounts = mock(AccountRepository.class);
        final CampusRepository campuses = mock(CampusRepository.class);
        final CampusServiceRepository services = mock(CampusServiceRepository.class);
        final ConversationRepository conversations = mock(ConversationRepository.class);
        final MessageRepository messages = mock(MessageRepository.class);
        final NotificationRepository notifications = mock(NotificationRepository.class);
        final SupportCaseEventRepository caseEvents = mock(SupportCaseEventRepository.class);
        final SupportCaseService service =
                new SupportCaseService(
                        cases,
                        accounts,
                        campuses,
                        services,
                        conversations,
                        messages,
                        notifications,
                        mock(MessageAttachmentService.class),
                        caseEvents,
                        mock(StudentRestrictionService.class),
                        mock(StudentEmailNotificationService.class));
        final Account student = account(1L, "Demo Student", "STUDENT", "cs1");
        final SupportCase supportCase = new SupportCase();
        final Conversation conversation = new Conversation();

        Fixture() {
            var campus = new Campus();
            campus.setCampusId("cs1");
            var service = new CampusService();
            service.setServiceId("sv1");
            service.setName("Academic support");
            service.setCategory("Học vụ");
            service.setDepartment("Phòng đào tạo");
            supportCase.setCaseId(10L);
            supportCase.setCaseNumber("MH-CASE-001");
            supportCase.setStudent(student);
            supportCase.setCampus(campus);
            supportCase.setService(service);
            supportCase.setStatus("OPEN");
            supportCase.setCreatedAt(LocalDateTime.now());
            supportCase.setSubject("Need help");
            supportCase.setSummary("A student needs help with a campus service.");
            conversation.setConversationId(20L);
            conversation.setStudent(student);
            conversation.setSupportCase(supportCase);
            when(cases.findByCaseId(10L)).thenReturn(Optional.of(supportCase));
            when(cases.save(any(SupportCase.class)))
                    .thenAnswer(invocation -> invocation.getArgument(0));
            when(conversations.findFirstBySupportCase_CaseIdOrderByUpdatedAtDesc(10L))
                    .thenReturn(Optional.of(conversation));
        }

        Account account(Long id, String name, String role, String campusId) {
            var campus = new Campus();
            campus.setCampusId(campusId);
            var account = new Account();
            account.setAccountId(id);
            account.setFullName(name);
            account.setRole(role);
            account.setActive(true);
            account.setCampus(campus);
            return account;
        }
    }
}
