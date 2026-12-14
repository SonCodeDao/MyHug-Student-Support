package edu.myhug.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import edu.myhug.domain.*;
import edu.myhug.repository.*;
import edu.myhug.web.PortalText;
import edu.myhug.web.SessionUser;
import java.time.LocalDateTime;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

class ApplicationServiceTest {
  @Test
  void anotherStudentCannotReadTheApplication() {
    var f = new Fixture();
    assertThrows(
        IllegalArgumentException.class,
        () ->
            f.service.accessible(
                10L, new SessionUser(2L, "other", "Other student", "STUDENT", "cs1")));
  }

  @Test
  void staffAtAnotherCampusCannotReadTheApplication() {
    var f = new Fixture();
    assertThrows(
        IllegalArgumentException.class,
        () -> f.service.accessible(10L, new SessionUser(3L, "staff", "Staff", "STAFF", "cs2")));
  }

  @Test
  void submissionRequiresProcedureSpecificFieldsEvenWithAnAttachment() {
    var f = new Fixture();
    when(f.attachments.countByApplicationIdAndAttachmentType(10L, "STUDENT")).thenReturn(1L);
    assertThrows(
        IllegalArgumentException.class,
        () ->
            f.service.save(
                10L,
                "Purpose longer than ten",
                "Supporting information",
                "ONLINE",
                true,
                Map.of(),
                f.student));
    verify(f.applications, never()).save(any());
  }

  @Test
  void canSubmitProcedureWithoutFilesWhenAllFormFieldsAreComplete() {
    var f = new Fixture();
    f.item.setProcedureId("phuc-khao");
    when(f.procedures.findById("phuc-khao")).thenReturn(Optional.of(f.procedure("phuc-khao")));
    when(f.applications.findByStudentIdOrderByUpdatedAtDesc(1L)).thenReturn(List.of(f.item));

    f.service.save(
        10L,
        "Purpose longer than ten",
        "Supporting information",
        "ONLINE",
        true,
        Map.of("field_semester", "2026-1"),
        f.student);

    assertEquals("SUBMITTED", f.item.getStatus());
    verify(f.applications).save(f.item);
    verify(f.attachments, never()).countByApplicationIdAndAttachmentType(10L, "STUDENT");
  }

  @Test
  void submittingAnApplicationNotifiesTheDepartmentIntakeTeam() {
    var f = new Fixture();
    f.item.setProcedureId("phuc-khao");
    when(f.procedures.findById("phuc-khao")).thenReturn(Optional.of(f.procedure("phuc-khao")));
    when(f.applications.findByStudentIdOrderByUpdatedAtDesc(1L)).thenReturn(List.of(f.item));
    var staff = new Account();
    staff.setAccountId(3L);
    staff.setRole("STAFF");
    when(f.accounts
            .findByCampus_CampusIdAndDepartmentIgnoreCaseAndRoleInAndActiveTrueOrderByFullNameAsc(
                "cs1", "Phòng đào tạo", List.of("STAFF", "DEPARTMENT_MANAGER")))
        .thenReturn(List.of(staff));

    f.service.save(
        10L,
        "Purpose longer than ten",
        "Supporting information",
        "ONLINE",
        true,
        Map.of("field_semester", "2026-1"),
        f.student);

    var saved = org.mockito.ArgumentCaptor.forClass(edu.myhug.domain.Notification.class);
    verify(f.notifications, times(2)).save(saved.capture());
    assertEquals(
        List.of("/student/applications/10", "/staff/workspace"),
        saved.getAllValues().stream().map(edu.myhug.domain.Notification::getActionUrl).toList());
  }

  @Test
  void anApprovedApplicationCannotBeEdited() {
    var f = new Fixture();
    f.item.setStatus("APPROVED");
    assertThrows(
        IllegalArgumentException.class,
        () ->
            f.service.save(
                10L,
                "Changed purpose",
                "Changed information",
                "ONLINE",
                false,
                Map.of(),
                f.student));
  }

  @Test
  void aFileWithAPdfExtensionButWrongContentsIsRejected() {
    var f = new Fixture();
    var fake =
        new MockMultipartFile("file", "document.pdf", "application/pdf", "not a pdf".getBytes());
    assertThrows(IllegalArgumentException.class, () -> f.service.upload(10L, fake, f.student));
    verify(f.attachments, never()).save(any());
  }

  @Test
  void staffCannotApproveEvenBeforeApprovalIsRequested() {
    var f = new Fixture();
    assertThrows(
        IllegalArgumentException.class,
        () -> f.service.review(10L, "APPROVED", "All supporting documents checked", f.staff));
    f.item.setStatus("SUBMITTED");
    assertThrows(
        IllegalArgumentException.class,
        () -> f.service.review(10L, "APPROVED", "All supporting documents checked", f.staff));
  }

  @Test
  void processingAndFinalApprovalBelongToDifferentPeople() {
    var f = new Fixture();
    f.item.setStatus("SUBMITTED");
    f.service.review(10L, "REVIEWING", "", f.staff);
    assertEquals(f.staff.accountId(), f.item.getAssigneeId());
    f.service.review(
        10L, "APPROVAL_PENDING", "Documents checked and recommendation prepared", f.staff);
    assertEquals("APPROVAL_PENDING", f.item.getStatus());
    assertThrows(
        IllegalArgumentException.class,
        () -> f.service.review(10L, "APPROVED", "Approved after independent review", f.staff));

    var manager =
        new SessionUser(
            4L, "manager", "Demo Manager", "DEPARTMENT_MANAGER", "cs1", "Phòng đào tạo");
    f.service.review(10L, "APPROVED", "Approved after independent review", manager);
    assertEquals("APPROVED", f.item.getStatus());
    assertEquals(4L, f.item.getDecisionById());
    assertNotNull(f.item.getDecisionAt());
  }

  @Test
  void submittingWorkForApprovalNotifiesTheDepartmentManager() {
    var f = new Fixture();
    f.item.setStatus("REVIEWING");
    f.item.setAssigneeId(f.staff.accountId());
    var manager = new Account();
    manager.setAccountId(4L);
    manager.setRole("DEPARTMENT_MANAGER");
    when(f.accounts
            .findByCampus_CampusIdAndDepartmentIgnoreCaseAndRoleInAndActiveTrueOrderByFullNameAsc(
                "cs1", "Phòng đào tạo", List.of("DEPARTMENT_MANAGER")))
        .thenReturn(List.of(manager));

    f.service.review(
        10L, "APPROVAL_PENDING", "Documents checked and recommendation prepared", f.staff);

    var saved = org.mockito.ArgumentCaptor.forClass(edu.myhug.domain.Notification.class);
    verify(f.notifications, times(2)).save(saved.capture());
    assertEquals("/staff/applications/10", saved.getAllValues().get(1).getActionUrl());
  }

  @Test
  void departmentManagerAssignmentRecordsTheHandoffAndNotifiesTheNewOwner() {
    var f = new Fixture();
    f.item.setStatus("SUBMITTED");
    var target = new Account();
    target.setAccountId(5L);
    target.setFullName("Receiving Staff");
    target.setRole("STAFF");
    target.setActive(true);
    target.setDepartment("Phòng đào tạo");
    var campus = new Campus();
    campus.setCampusId("cs1");
    target.setCampus(campus);
    when(f.accounts.findById(5L)).thenReturn(Optional.of(target));
    var manager =
        new SessionUser(
            4L, "manager", "Demo Manager", "DEPARTMENT_MANAGER", "cs1", "Phòng đào tạo");

    f.service.assign(10L, 5L, "This staff member handles records", manager);

    assertEquals(5L, f.item.getAssigneeId());
    assertNotNull(f.item.getAssignedAt());
    var event = org.mockito.ArgumentCaptor.forClass(ApplicationEvent.class);
    verify(f.events, times(2)).save(event.capture());
    var history = event.getAllValues();
    assertEquals("ASSIGNED", history.get(0).getAction());
    assertFalse(history.get(0).getNote().contains("handles records"));
    assertTrue(history.get(1).isInternal());
    verify(f.notifications, times(2)).save(any());
  }

  @Test
  void departmentManagerCannotAssignAcrossCampuses() {
    var f = new Fixture();
    var target = new Account();
    target.setAccountId(5L);
    target.setFullName("Other Campus Staff");
    target.setRole("STAFF");
    target.setActive(true);
    target.setDepartment("Phòng đào tạo");
    var campus = new Campus();
    campus.setCampusId("cs2");
    target.setCampus(campus);
    when(f.accounts.findById(5L)).thenReturn(Optional.of(target));
    var manager =
        new SessionUser(
            4L, "manager", "Demo Manager", "DEPARTMENT_MANAGER", "cs1", "Phòng đào tạo");
    assertThrows(
        IllegalArgumentException.class,
        () -> f.service.assign(10L, 5L, "This staff member handles records", manager));
    verify(f.applications, never()).save(any());
  }

  @Test
  void assignedProcessorCanTransferToAnotherStaffMemberInTheSameDepartment() {
    var f = new Fixture();
    f.item.setStatus("REVIEWING");
    f.item.setAssigneeId(f.staff.accountId());
    var target = new Account();
    target.setAccountId(5L);
    target.setFullName("Receiving Staff");
    target.setRole("STAFF");
    target.setActive(true);
    target.setDepartment("Phòng đào tạo");
    var campus = new Campus();
    campus.setCampusId("cs1");
    target.setCampus(campus);
    when(f.accounts.findById(5L)).thenReturn(Optional.of(target));

    f.service.assign(10L, 5L, "Switch to the records specialist", f.staff);

    assertEquals(f.staff.accountId(), f.item.getAssigneeId());
    assertEquals(5L, f.item.getPendingAssigneeId());
    var recipient = new SessionUser(5L, "recipient", "Records Staff", "STAFF", "cs1", "Phòng đào tạo");
    assertThrows(IllegalArgumentException.class,
        () -> f.service.review(10L, "NOTE", "Attempt before acceptance", recipient));
    assertThrows(IllegalArgumentException.class,
        () -> f.service.review(10L, "APPROVAL_PENDING", "Cannot submit during handoff", f.staff));

    f.service.acceptHandoff(10L, recipient);

    assertEquals(5L, f.item.getAssigneeId());
    assertNull(f.item.getPendingAssigneeId());
    assertThrows(IllegalArgumentException.class, () -> f.service.accessible(10L, f.staff));
    verify(f.notifications, times(4)).save(any());
  }

  @Test
  void studentCannotDownloadManagerResultBeforeApplicationApproval() {
    var f = new Fixture();
    f.item.setStatus("APPROVAL_PENDING");
    var file = new ApplicationAttachment();
    file.setAttachmentId(88L);
    file.setApplicationId(10L);
    file.setAttachmentType("RESULT");
    when(f.attachments.findById(88L)).thenReturn(Optional.of(file));
    assertThrows(IllegalArgumentException.class, () -> f.service.attachment(88L, f.student));
  }

  @Test
  void assignedProcessorCanAttachAValidatedResultFile() throws Exception {
    var f = new Fixture();
    f.item.setStatus("REVIEWING");
    f.item.setAssigneeId(f.staff.accountId());
    when(f.attachments.countByApplicationIdAndAttachmentType(10L, "RESULT")).thenReturn(0L);
    var pdf =
        new MockMultipartFile("file", "result.pdf", "application/pdf", "%PDF-1.7 demo".getBytes());

    f.service.uploadResult(10L, pdf, f.staff);

    var saved = org.mockito.ArgumentCaptor.forClass(ApplicationAttachment.class);
    verify(f.attachments).save(saved.capture());
    assertEquals("RESULT", saved.getValue().getAttachmentType());
    var event = org.mockito.ArgumentCaptor.forClass(ApplicationEvent.class);
    verify(f.events).save(event.capture());
    assertTrue(event.getValue().isInternal());
  }

  @Test
  void internalNoteDoesNotNotifyTheStudent() {
    var f = new Fixture();
    f.item.setStatus("REVIEWING");
    f.item.setAssigneeId(f.staff.accountId());
    f.service.review(10L, "NOTE", "A private note for staff", f.staff);
    var captured = org.mockito.ArgumentCaptor.forClass(ApplicationEvent.class);
    verify(f.events).save(captured.capture());
    assertTrue(captured.getValue().isInternal());
    verifyNoInteractions(f.notifications);
  }

  @Test
  void staffInWrongDepartmentCannotClaimUnassignedApplication() {
    var f = new Fixture();
    f.item.setStatus("SUBMITTED");
    var otherDepartment =
        new SessionUser(6L, "other", "Other Staff", "STAFF", "cs1", "Phòng tài chính");

    assertThrows(IllegalArgumentException.class,
        () -> f.service.review(10L, "REVIEWING", "", otherDepartment));
    assertNull(f.item.getAssigneeId());
    verify(f.applications, never()).save(any());
  }

  @Test
  void managerCannotDecideFromAnOutdatedVersion() {
    var f = new Fixture();
    f.item.setStatus("APPROVAL_PENDING");
    f.item.setVersion(3L);
    f.item.setAssigneeId(f.staff.accountId());
    var manager =
        new SessionUser(4L, "manager", "Demo Manager", "DEPARTMENT_MANAGER", "cs1", "Phòng đào tạo");

    assertThrows(IllegalArgumentException.class,
        () -> f.service.review(10L, "APPROVED", "Đồng ý cấp kết quả.", 2L, manager));
    assertEquals("APPROVAL_PENDING", f.item.getStatus());
    verify(f.applications, never()).save(any());
  }

  @Test
  void resubmissionKeepsProcessorAndExtendsDeadlineOnlyByWaitingTime() {
    var f = new Fixture();
    var now = LocalDateTime.now();
    var submitted = now.minusDays(2);
    f.item.setStatus("NEEDS_INFO");
    f.item.setAssigneeId(f.staff.accountId());
    f.item.setSubmittedAt(submitted);
    when(f.procedures.findById("test")).thenReturn(Optional.of(f.procedure("test")));
    f.item.setInformationRequestedAt(now.minusHours(1));
    f.item.setDueAt(now.plusHours(2));

    f.service.save(10L, "Purpose longer than ten", "Supporting information", "ONLINE",
        true, Map.of("field_semester", "2026-1"), f.student);

    assertEquals("REVIEWING", f.item.getStatus());
    assertEquals(f.staff.accountId(), f.item.getAssigneeId());
    assertEquals(submitted, f.item.getSubmittedAt());
    assertNull(f.item.getInformationRequestedAt());
    assertTrue(f.item.getDueAt().isAfter(now.plusHours(3).minusSeconds(1)));
    assertTrue(f.item.getDueAt().isBefore(now.plusHours(3).plusSeconds(5)));
  }

  @Test
  void reviewerWhoRecusedCannotSubmitAStaleDecision() {
    var f = new Fixture();
    f.item.setStatus("APPROVAL_PENDING");
    f.item.setVersion(3L);
    f.item.setAssigneeId(f.staff.accountId());
    f.item.setRecusedReviewerId(4L);
    f.item.setReviewerOverrideId(5L);
    var recused =
        new SessionUser(4L, "recused", "Original Manager", "DEPARTMENT_MANAGER", "cs1", "Phòng đào tạo");
    var replacement = new SessionUser(5L, "replacement", "New Reviewer", "ADMIN", "cs1");

    assertThrows(IllegalArgumentException.class,
        () -> f.service.review(10L, "APPROVED", "Đồng ý phát hành kết quả.", 3L, recused));
    assertTrue(f.service.canDecide(f.item, replacement));
    verify(f.applications, never()).save(any());
  }

  @Test
  void studentCannotDownloadSupersededResultByItsOriginalId() {
    var f = new Fixture();
    f.item.setStatus("APPROVED");
    var attachment = new ApplicationAttachment();
    attachment.setApplicationId(10L);
    attachment.setAttachmentType("SUPERSEDED");
    when(f.attachments.findById(123L)).thenReturn(Optional.of(attachment));

    assertThrows(IllegalArgumentException.class, () -> f.service.attachment(123L, f.student));
  }

  @Test
  void futureLossDateIdentifiesTheInvalidProcedureField() {
    var f = new Fixture();
    var definition = f.procedure("test");
    definition.setFieldsSpec("lostDate|Ngày thất lạc|date|required");
    when(f.procedures.findById("test")).thenReturn(Optional.of(definition));

    var error = assertThrows(ApplicationService.InvalidApplicationField.class,
        () -> f.service.save(10L, "Purpose longer than ten", "Supporting information",
            "ONLINE", true,
            Map.of("field_lostDate", java.time.LocalDate.now().plusDays(1).toString()), f.student));

    assertEquals("field_lostDate", error.field());
    assertEquals("DRAFT", f.item.getStatus());
    verify(f.applications, never()).save(any());
  }

  @Test
  void adminCanRecoverUnavailableReviewerWithoutRestoringRecusedReviewers() {
    var f = new Fixture();
    f.item.setStatus("APPROVAL_PENDING");
    f.item.setVersion(3L);
    f.item.setAssigneeId(f.staff.accountId());
    f.item.setRecusedReviewerId(4L);
    f.item.setReviewerOverrideId(5L);
    var admin = new SessionUser(6L, "admin", "Admin", "ADMIN", "cs1");
    var adminAccount = new Account();
    adminAccount.setAccountId(6L);
    adminAccount.setRole("ADMIN");
    adminAccount.setActive(true);
    adminAccount.setFullName("Admin");
    var formerReviewer = new Account();
    formerReviewer.setAccountId(5L);
    formerReviewer.setRole("ADMIN");
    formerReviewer.setActive(false);
    when(f.accounts.findByAccountId(5L)).thenReturn(Optional.of(formerReviewer));
    when(f.accounts.findByRoleInAndActiveTrueOrderByFullNameAsc(List.of("ADMIN", "DEPARTMENT_MANAGER")))
        .thenReturn(List.of(adminAccount));

    f.service.recuseReviewer(10L, 6L, "Người duyệt thay đã bị khóa.", 3L, admin);

    assertEquals(6L, f.item.getReviewerOverrideId());
    assertEquals(4L, f.item.getRecusedReviewerId());
    assertEquals("APPROVAL_PENDING", f.item.getStatus());
    assertTrue(f.service.canDecide(f.item, admin));
    verify(f.events).save(argThat(event -> "REVIEWER_RECOVERED".equals(event.getAction())));
  }

  @Test
  void employeeMovedToAnotherDepartmentCanBeRemovedFromTheOldApplication() {
    var f = new Fixture();
    f.item.setStatus("REVIEWING");
    f.item.setAssigneeId(f.staff.accountId());
    var staff = new Account();
    staff.setRole("STAFF");
    staff.setActive(true);
    staff.setDepartment("Phòng khác");
    var campus = new Campus();
    campus.setCampusId("cs1");
    staff.setCampus(campus);
    when(f.accounts.findByAccountId(f.staff.accountId())).thenReturn(Optional.of(staff));
    when(f.procedures.findById("test")).thenReturn(Optional.of(f.procedure("test")));
    var manager = new SessionUser(4L, "manager", "Manager", "DEPARTMENT_MANAGER", "cs1", "Phòng đào tạo");

    f.service.recoverUnstaffed(10L, manager);

    assertNull(f.item.getAssigneeId());
    assertEquals("SUBMITTED", f.item.getStatus());
  }

  private static class Fixture {
    final StudentApplicationRepository applications = mock(StudentApplicationRepository.class);
    final ProcedureDefinitionRepository procedures = mock(ProcedureDefinitionRepository.class);
    final ApplicationAttachmentRepository attachments = mock(ApplicationAttachmentRepository.class);
    final ApplicationEventRepository events = mock(ApplicationEventRepository.class);
    final AccountRepository accounts = mock(AccountRepository.class);
    final NotificationRepository notifications = mock(NotificationRepository.class);
    final ApplicationService service =
        new ApplicationService(
            applications,
            procedures,
            attachments,
            events,
            accounts,
            notifications,
            new PortalText(),
            new ObjectMapper());
    final SessionUser student = new SessionUser(1L, "student", "Demo Student", "STUDENT", "cs1");
    final SessionUser staff = new SessionUser(3L, "staff", "Demo Staff", "STAFF", "cs1", "Phòng đào tạo");
    final StudentApplication item = new StudentApplication();

    Fixture() {
      item.setApplicationId(10L);
      item.setStudentId(1L);
      item.setCampusId("cs1");
      item.setStatus("DRAFT");
      item.setProcedureId("test");
      item.setCreatedAt(LocalDateTime.now());
      var p = new ProcedureDefinition();
      p.setProcedureId("test");
      p.setActive(true);
      p.setDepartment("Phòng đào tạo");
      p.setFieldsSpec("semester|Semester|text|required");
      when(applications.findById(10L)).thenReturn(Optional.of(item));
      when(applications.findForUpdate(10L)).thenReturn(Optional.of(item));
      when(procedures.findById("test")).thenReturn(Optional.of(p));
      when(accounts.lockByAccountId(1L)).thenReturn(Optional.of(new Account()));
    }

    private ProcedureDefinition procedure(String id) {
      var p = new ProcedureDefinition();
      p.setProcedureId(id);
      p.setTitle("Demo procedure");
      p.setActive(true);
      p.setDepartment("Phòng đào tạo");
      p.setFieldsSpec("semester|Semester|text|required");
      return p;
    }
  }
}
