package edu.myhug.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import edu.myhug.domain.Account;
import edu.myhug.domain.Campus;
import edu.myhug.repository.AccountRepository;
import java.util.Locale;
import java.util.Optional;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.servlet.i18n.SessionLocaleResolver;

class AuthInterceptorTest {
  private final AccountRepository accounts = mock(AccountRepository.class);
  private final AuthInterceptor interceptor = new AuthInterceptor(accounts);

  private Account signIn(MockHttpServletRequest request, SessionUser user) {
    var campus = new Campus();
    campus.setCampusId(user.campusId());
    var account = new Account();
    account.setAccountId(user.accountId());
    account.setUsername(user.username());
    account.setFullName(user.fullName());
    account.setActive(true);
    account.setRole(user.role());
    account.setCampus(campus);
    account.setDepartment(user.department());
    when(accounts.findByAccountId(user.accountId())).thenReturn(Optional.of(account));
    AuthInterceptor.signIn(request, user);
    return account;
  }

  @Test
  void accountDisabledAfterSignInLosesAccessOnTheNextRequest() throws Exception {
    var request = request("/staff/workspace");
    var account = signIn(request, new SessionUser(1L, "staff", "Staff", "STAFF", "cs1"));
    account.setActive(false);

    var response = new MockHttpServletResponse();
    assertFalse(interceptor.preHandle(request, response, new Object()));
    assertTrue(response.getRedirectedUrl().startsWith("/login?"));
    assertEquals(null, AuthInterceptor.current(request));
  }

  @Test
  void departmentChangeIsAppliedToAnOpenSession() throws Exception {
    var request = request("/staff/workspace");
    var account = signIn(request, new SessionUser(1L, "staff", "Staff", "STAFF", "cs1", "Old"));
    account.setDepartment("New");
    assertTrue(interceptor.preHandle(request, new MockHttpServletResponse(), new Object()));
    assertEquals("New", AuthInterceptor.current(request).department());
  }

  @Test
  void legacyAcademicRoutesAreUnavailableEvenWithAStudentSession() throws Exception {
    for (String path : new String[] {
        "/student/academics", "/lecturer/schedule", "/staff/academic-schedule",
        "/staff/academic-changes", "/ops/simulator"}) {
      var request = request(path);
      signIn(request, new SessionUser(1L, "student", "Student", "STUDENT", "cs1"));
      var response = new MockHttpServletResponse();
      assertFalse(interceptor.preHandle(request, response, new Object()));
      assertEquals(404, response.getStatus());
    }
  }

  @Test
  void adminAndStaffCannotImpersonateStudentAssistantSessions() throws Exception {
    for (String role : new String[] {"ADMIN", "STAFF", "SUPERVISOR"}) {
      var request = request("/assistant");
      signIn(request, new SessionUser(3L, "internal", "Internal", role, "cs1"));
      var response = new MockHttpServletResponse();
      assertFalse(interceptor.preHandle(request, response, new Object()));
      assertEquals("/access-denied", response.getRedirectedUrl());
    }
  }

  @Test
  void redirectsAnonymousUsersToLoginWithRequestedPath() throws Exception {
    MockHttpServletRequest request = request("/student/cases/4");
    MockHttpServletResponse response = new MockHttpServletResponse();

    assertFalse(interceptor.preHandle(request, response, new Object()));
    assertEquals("/login?next=%2Fstudent%2Fcases%2F4", response.getRedirectedUrl());
    assertEquals("BLOCKED", request.getAttribute(AuthInterceptor.REQUEST_ACCESS_RESULT));
  }

  @Test
  void studentCanUseStudentRoutesButCannotEnterStaffOrAdminAreas() throws Exception {
    MockHttpServletRequest studentRequest = request("/student");
    signIn(
        studentRequest, new SessionUser(1L, "demo.student", "Sinh viên", "STUDENT", "cs1"));
    assertTrue(interceptor.preHandle(studentRequest, new MockHttpServletResponse(), new Object()));

    MockHttpServletRequest staffRequest = request("/staff");
    signIn(
        staffRequest, new SessionUser(1L, "demo.student", "Sinh viên", "STUDENT", "cs1"));
    MockHttpServletResponse staffResponse = new MockHttpServletResponse();
    assertFalse(interceptor.preHandle(staffRequest, staffResponse, new Object()));
    assertEquals("/access-denied", staffResponse.getRedirectedUrl());
    assertEquals("BLOCKED", staffRequest.getAttribute(AuthInterceptor.REQUEST_ACCESS_RESULT));

    MockHttpServletRequest adminRequest = request("/admin");
    signIn(
        adminRequest, new SessionUser(1L, "demo.student", "Sinh viên", "STUDENT", "cs1"));
    MockHttpServletResponse adminResponse = new MockHttpServletResponse();
    assertFalse(interceptor.preHandle(adminRequest, adminResponse, new Object()));
    assertEquals("/access-denied", adminResponse.getRedirectedUrl());
  }

  @Test
  void supervisorCanUseCampusOperationsButNotAdminConfiguration() throws Exception {
    MockHttpServletRequest opsRequest = request("/ops");
    signIn(
        opsRequest, new SessionUser(2L, "demo.supervisor", "Giám sát", "SUPERVISOR", "cs1"));
    assertTrue(interceptor.preHandle(opsRequest, new MockHttpServletResponse(), new Object()));

    MockHttpServletRequest adminRequest = request("/admin/services");
    signIn(
        adminRequest, new SessionUser(2L, "demo.supervisor", "Giám sát", "SUPERVISOR", "cs1"));
    MockHttpServletResponse response = new MockHttpServletResponse();
    assertFalse(interceptor.preHandle(adminRequest, response, new Object()));
    assertEquals("/access-denied", response.getRedirectedUrl());
  }

  @Test
  void departmentManagerCanOpenScopedSupportQueueButNotCounterOperations() throws Exception {
    var queueRequest = request("/staff");
    signIn(
        queueRequest,
        new SessionUser(
            4L, "demo.manager", "Manager", "DEPARTMENT_MANAGER", "cs1", "Phòng đào tạo"));
    assertTrue(interceptor.preHandle(queueRequest, new MockHttpServletResponse(), new Object()));

    var counterRequest = request("/staff/queue/call-next");
    signIn(
        counterRequest,
        new SessionUser(
            4L, "demo.manager", "Manager", "DEPARTMENT_MANAGER", "cs1", "Phòng đào tạo"));
    var counterResponse = new MockHttpServletResponse();
    assertFalse(interceptor.preHandle(counterRequest, counterResponse, new Object()));
    assertEquals("/access-denied", counterResponse.getRedirectedUrl());
  }

  @Test
  void publicKioskAndBoardDoNotRequireAnAccount() throws Exception {
    assertTrue(
        interceptor.preHandle(
            request("/queue/kiosk"), new MockHttpServletResponse(), new Object()));
    assertTrue(
        interceptor.preHandle(
            request("/queue/board"), new MockHttpServletResponse(), new Object()));
    assertTrue(
        interceptor.preHandle(
            request("/queue/lookup"), new MockHttpServletResponse(), new Object()));
    assertTrue(
        interceptor.preHandle(
            request("/queue/ticket/42"), new MockHttpServletResponse(), new Object()));
  }

  @Test
  void publicServiceCatalogAndInformationPagesDoNotRequireAnAccount() throws Exception {
    assertTrue(
        interceptor.preHandle(request("/services"), new MockHttpServletResponse(), new Object()));
    assertTrue(
        interceptor.preHandle(
            request("/services/student-records"), new MockHttpServletResponse(), new Object()));
    assertTrue(
        interceptor.preHandle(request("/home/about"), new MockHttpServletResponse(), new Object()));
    assertTrue(
        interceptor.preHandle(request("/home/help"), new MockHttpServletResponse(), new Object()));
  }

  @Test
  void signInPreservesTheSelectedLanguageWhileRotatingTheSession() {
    MockHttpServletRequest request = request("/login");
    request
        .getSession(true)
        .setAttribute(SessionLocaleResolver.LOCALE_SESSION_ATTRIBUTE_NAME, Locale.ENGLISH);
    String oldSessionId = request.getSession(false).getId();

    signIn(
        request, new SessionUser(1L, "demo.student", "Student", "STUDENT", "cs1"));

    assertFalse(oldSessionId.equals(request.getSession(false).getId()));
    assertEquals(
        Locale.ENGLISH,
        request
            .getSession(false)
            .getAttribute(SessionLocaleResolver.LOCALE_SESSION_ATTRIBUTE_NAME));
  }

  private MockHttpServletRequest request(String path) {
    MockHttpServletRequest request = new MockHttpServletRequest();
    request.setRequestURI(path);
    return request;
  }
}
