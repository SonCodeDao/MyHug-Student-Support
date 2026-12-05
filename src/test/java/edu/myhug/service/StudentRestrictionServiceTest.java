package edu.myhug.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import edu.myhug.domain.*;
import edu.myhug.repository.*;
import edu.myhug.web.SessionUser;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.Optional;

class StudentRestrictionServiceTest {
    private final StudentRestrictionRepository restrictions =
            mock(StudentRestrictionRepository.class);
    private final SupportCaseRepository cases = mock(SupportCaseRepository.class);
    private final AccountRepository accounts = mock(AccountRepository.class);
    private final NotificationRepository notifications = mock(NotificationRepository.class);
    private final StudentRestrictionService service =
            new StudentRestrictionService(restrictions, cases, accounts, notifications);

    @Test
    void onlyAdminSupervisorOrDepartmentManagerCanRestrict() {
        var staff = new SessionUser(20L, "staff", "Staff", "STAFF", "cs1", "Phòng tài chính");
        assertThrows(
                IllegalArgumentException.class,
                () -> service.restrictForCase(1, 7, "Gửi yêu cầu spam nhiều lần", staff));
        verifyNoInteractions(cases, accounts, restrictions, notifications);
    }

    @Test
    void departmentManagerCanManageOnlyTheirCampusAndDepartment() {
        var supportCase = sampleCase("Phòng tài chính", "cs1");
        var manager =
                new SessionUser(
                        21L, "manager", "Manager", "DEPARTMENT_MANAGER", "cs1", "Phòng đào tạo");
        when(cases.findByCaseId(1L)).thenReturn(Optional.of(supportCase));
        assertThrows(
                IllegalArgumentException.class,
                () -> service.restrictForCase(1, 7, "Gửi yêu cầu spam nhiều lần", manager));
        assertFalse(service.canManageCase(supportCase, manager));
        verify(restrictions, never()).save(any());
    }

    @Test
    void supervisorCanApplyTimeLimitedRestrictionAndStudentCanStillUseOpenCases() {
        var supportCase = sampleCase("Phòng tài chính", "cs1");
        var supervisor = new SessionUser(22L, "supervisor", "Supervisor", "SUPERVISOR", "cs1");
        var supervisorAccount = new Account();
        supervisorAccount.setAccountId(22L);
        supervisorAccount.setRole("SUPERVISOR");
        when(cases.findByCaseId(1L)).thenReturn(Optional.of(supportCase));
        when(restrictions
                        .findFirstByStudent_AccountIdAndRevokedAtIsNullAndExpiresAtAfterOrderByCreatedAtDesc(
                                eq(30L), any()))
                .thenReturn(Optional.empty());
        when(accounts.findById(22L)).thenReturn(Optional.of(supervisorAccount));
        when(restrictions.save(any(StudentRestriction.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        var item = service.restrictForCase(1, 7, "Gửi yêu cầu trùng lặp nhiều lần", supervisor);

        assertEquals(30L, item.getStudent().getAccountId());
        assertEquals("Gửi yêu cầu trùng lặp nhiều lần", item.getReason());
        assertTrue(item.getExpiresAt().isAfter(item.getCreatedAt().plusDays(6)));
        assertTrue(service.canManageCase(supportCase, supervisor));
        verify(notifications).save(any(Notification.class));
    }

    @Test
    void activeRestrictionBlocksOnlyNewCaseCreation() {
        var active = new StudentRestriction();
        active.setExpiresAt(LocalDateTime.now().plusDays(1));
        when(restrictions
                        .findFirstByStudent_AccountIdAndRevokedAtIsNullAndExpiresAtAfterOrderByCreatedAtDesc(
                                eq(30L), any()))
                .thenReturn(Optional.of(active));
        assertFalse(service.canOpenNewCase(30L));
        assertThrows(IllegalArgumentException.class, () -> service.requireCanOpenNewCase(30L));
    }

    private SupportCase sampleCase(String department, String campusId) {
        var student = new Account();
        student.setAccountId(30L);
        student.setRole("STUDENT");
        var campus = new Campus();
        campus.setCampusId(campusId);
        var service = new CampusService();
        service.setDepartment(department);
        var supportCase = new SupportCase();
        supportCase.setStudent(student);
        supportCase.setCampus(campus);
        supportCase.setService(service);
        return supportCase;
    }
}
