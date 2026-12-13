package edu.myhug.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import edu.myhug.domain.*;
import edu.myhug.repository.*;
import edu.myhug.web.SessionUser;
import java.time.LocalDateTime;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class SupportCaseServiceTest {
  @Test
  void onlyAssignedStaffAndPendingRecipientCanReadAnAssignedCase() {
    var f = new Fixture();
    var owner = f.account(2L, "Owner", "STAFF", "cs1");
    var receiver = f.account(3L, "Receiver", "STAFF", "cs1");
    var other = new SessionUser(4L, "other", "Other staff", "STAFF", "cs1");
    var ownerUser = new SessionUser(2L, "owner", "Owner", "STAFF", "cs1");
    var receiverUser = new SessionUser(3L, "receiver", "Receiver", "STAFF", "cs1");
    assertDoesNotThrow(() -> f.service.threadForStaff(10L, other));
    f.supportCase.setAssignee(owner);
    f.supportCase.setStatus("IN_PROGRESS");
    assertThrows(IllegalArgumentException.class, () -> f.service.threadForStaff(10L, other));
    assertThrows(IllegalArgumentException.class, () -> f.service.timelineForStaff(10L, other));
    assertDoesNotThrow(() -> f.service.threadForStaff(10L, ownerUser));
    f.supportCase.setPendingAssignee(receiver);
    assertDoesNotThrow(() -> f.service.threadForStaff(10L, receiverUser));
    f.service.acceptHandoff(10L, receiverUser);
    assertThrows(IllegalArgumentException.class, () -> f.service.threadForStaff(10L, ownerUser));
    assertDoesNotThrow(() -> f.service.threadForStaff(10L, receiverUser));
  }

  @Test
  void supervisorCanAssignAnUnownedRequestImmediately() {
    var f = new Fixture();
    var target = f.account(3L, "Receiving Staff", "STAFF", "cs1");
    when(f.accounts.findById(3L)).thenReturn(Optional.of(target));
    when(f.accounts.findById(4L))
        .thenReturn(Optional.of(f.account(4L, "Demo Supervisor", "SUPERVISOR", "cs1")));
    var supervisor = new SessionUser(4L, "supervisor", "Demo Supervisor", "SUPERVISOR", "cs1");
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
  void handoffKeepsOwnerUntilRecipientConfirms() {
    var f = new Fixture();
    var owner = f.account(2L, "Owner", "STAFF", "cs1");
    var target = f.account(3L, "Receiving Staff", "STAFF", "cs1");
    f.supportCase.setAssignee(owner);
    f.supportCase.setStatus("IN_PROGRESS");
    when(f.accounts.findById(2L)).thenReturn(Optional.of(owner));
    when(f.accounts.findById(3L)).thenReturn(Optional.of(target));
    var sender = new SessionUser(2L, "owner", "Owner", "STAFF", "cs1");
    var receiver = new SessionUser(3L, "receiver", "Receiving Staff", "STAFF", "cs1");

    f.service.assign(10L, 3L, "Chuyển người có chuyên môn xử lý.", sender);

    assertSame(owner, f.supportCase.getAssignee());
    assertSame(target, f.supportCase.getPendingAssignee());
    assertTrue(f.supportCase.getHandoffDueAt().isAfter(LocalDateTime.now()));
    assertThrows(IllegalArgumentException.class, () -> f.service.acceptHandoff(10L, sender));
    assertThrows(
        IllegalArgumentException.class,
        () -> f.service.updateStatus(10L, "APPROVAL_PENDING", sender));

    f.service.acceptHandoff(10L, receiver);

    assertSame(target, f.supportCase.getAssignee());
    assertNull(f.supportCase.getPendingAssignee());
    assertNull(f.supportCase.getHandoffDueAt());
    assertThrows(IllegalArgumentException.class, () -> f.service.acceptHandoff(10L, receiver));
    verify(f.caseEvents).save(argThat(event -> "HANDOFF_REQUESTED".equals(event.getEventType())));
    verify(f.caseEvents).save(argThat(event -> "TRANSFERRED".equals(event.getEventType())));
  }

  @Test
  void overdueHandoffCanBeReplacedAndRevokedWithoutChangingOwner() {
    var f = new Fixture();
    var owner = f.account(2L, "Owner", "STAFF", "cs1");
    var target = f.account(3L, "Previous Recipient", "STAFF", "cs1");
    var replacement = f.account(4L, "New Recipient", "STAFF", "cs1");
    f.supportCase.setAssignee(owner);
    f.supportCase.setPendingAssignee(target);
    f.supportCase.setHandoffDueAt(LocalDateTime.now().minusHours(1));
    when(f.accounts.findById(2L)).thenReturn(Optional.of(owner));
    when(f.accounts.findById(4L)).thenReturn(Optional.of(replacement));
    var sender = new SessionUser(2L, "owner", "Owner", "STAFF", "cs1");
    var oldRecipient = new SessionUser(3L, "receiver", "Previous Recipient", "STAFF", "cs1");

    f.service.assign(10L, 4L, "Người nhận trước chưa phản hồi.", sender);

    assertSame(owner, f.supportCase.getAssignee());
    assertSame(replacement, f.supportCase.getPendingAssignee());
    assertThrows(IllegalArgumentException.class, () -> f.service.acceptHandoff(10L, oldRecipient));

    f.service.cancelHandoff(10L, sender);

    assertSame(owner, f.supportCase.getAssignee());
    assertNull(f.supportCase.getPendingAssignee());
    assertNull(f.supportCase.getHandoffDueAt());
    verify(f.caseEvents, times(2))
        .save(argThat(event -> "HANDOFF_CANCELLED".equals(event.getEventType())));
  }

  @Test
  void staffCannotReplyToAnotherPersonsAssignedCase() {
    var f = new Fixture();
    f.supportCase.setAssignee(f.account(2L, "Owner", "STAFF", "cs1"));
    when(f.accounts.findById(3L)).thenReturn(Optional.of(f.account(3L, "Other", "STAFF", "cs1")));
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
            5L, "manager", "Academic Manager", "DEPARTMENT_MANAGER", "cs1", "Phòng đào tạo");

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
            5L, "manager", "Finance Manager", "DEPARTMENT_MANAGER", "cs1", "Phòng tài chính");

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
            5L, "manager", "Academic Manager", "DEPARTMENT_MANAGER", "cs1", "Phòng đào tạo");

    assertThrows(
        IllegalArgumentException.class,
        () -> f.service.reviewResolution(10L, "APPROVE", "", reviewer));
    verify(f.caseEvents, never()).save(any(SupportCaseEvent.class));
  }

  @Test
  void ownerCanResolveAfterRespondingEvenWhenSystemMessageIsLast() {
    var f = new Fixture();
    var owner = f.account(2L, "Assigned Staff", "STAFF", "cs1");
    f.supportCase.setAssignee(owner);
    f.supportCase.setStatus("IN_PROGRESS");
    f.supportCase.setSlaDueAt(LocalDateTime.now().plusHours(1));
    when(f.accounts.findById(2L)).thenReturn(Optional.of(owner));
    var response = new Message();
    response.setSenderRole("STAFF");
    var update = new Message();
    update.setSenderRole("SYSTEM");
    when(f.messages.findByConversation_ConversationIdOrderByCreatedAtAsc(20L))
        .thenReturn(java.util.List.of(response, update));

    f.service.updateStatus(
        10L, "RESOLVED", new SessionUser(2L, "owner", "Assigned Staff", "STAFF", "cs1"));

    assertEquals("RESOLVED", f.supportCase.getStatus());
    assertNull(f.supportCase.getSlaDueAt());
  }

  @Test
  void managerCannotApproveWhenStudentSentNewInformation() {
    var f = new Fixture();
    f.supportCase.setAssignee(f.account(2L, "Assigned Staff", "STAFF", "cs1"));
    f.supportCase.setStatus("APPROVAL_PENDING");
    when(f.accounts.findById(5L))
        .thenReturn(Optional.of(f.account(5L, "Manager", "DEPARTMENT_MANAGER", "cs1")));
    var update = new Message();
    update.setSenderRole("STUDENT");
    when(f.messages.findByConversation_ConversationIdOrderByCreatedAtAsc(20L))
        .thenReturn(java.util.List.of(update));
    var reviewer =
        new SessionUser(5L, "manager", "Manager", "DEPARTMENT_MANAGER", "cs1", "Phòng đào tạo");

    var error = assertThrows(IllegalArgumentException.class,
        () -> f.service.reviewResolution(10L, "APPROVE", "Đã kiểm tra.", reviewer));

    assertTrue(error.getMessage().contains("vừa gửi thêm thông tin"));
    assertEquals("APPROVAL_PENDING", f.supportCase.getStatus());
    verify(f.cases, never()).save(any(SupportCase.class));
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
            mock(StudentRestrictionService.class));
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
      when(cases.findForUpdate(10L)).thenReturn(Optional.of(supportCase));
      when(cases.save(any(SupportCase.class))).thenAnswer(invocation -> invocation.getArgument(0));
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
