package edu.myhug.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.servlet.i18n.SessionLocaleResolver;

import java.util.Locale;

class AuthInterceptorTest {
    private final AuthInterceptor interceptor = new AuthInterceptor();

    @Test
    void loginRedirectPreservesTheSelectedAcademicView() throws Exception {
        var request = request("/student/academics");
        request.setQueryString("view=schedule");
        var response = new MockHttpServletResponse();
        assertFalse(interceptor.preHandle(request, response, new Object()));
        assertEquals(
                "/login?next=%2Fstudent%2Facademics%3Fview%3Dschedule",
                response.getRedirectedUrl());
    }

    @Test
    void adminAndStaffDoNotImpersonateStudentAcademicSessions() throws Exception {
        for (String role : new String[] {"ADMIN", "STAFF", "SUPERVISOR"})
            for (String path : new String[] {"/student/academics", "/assistant"}) {
                var request = request(path);
                AuthInterceptor.signIn(
                        request, new SessionUser(3L, "internal", "Internal", role, "cs1"));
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
        AuthInterceptor.signIn(
                studentRequest, new SessionUser(1L, "demo.student", "Sinh viên", "STUDENT", "cs1"));
        assertTrue(
                interceptor.preHandle(studentRequest, new MockHttpServletResponse(), new Object()));

        MockHttpServletRequest staffRequest = request("/staff");
        AuthInterceptor.signIn(
                staffRequest, new SessionUser(1L, "demo.student", "Sinh viên", "STUDENT", "cs1"));
        MockHttpServletResponse staffResponse = new MockHttpServletResponse();
        assertFalse(interceptor.preHandle(staffRequest, staffResponse, new Object()));
        assertEquals("/access-denied", staffResponse.getRedirectedUrl());
        assertEquals("BLOCKED", staffRequest.getAttribute(AuthInterceptor.REQUEST_ACCESS_RESULT));

        MockHttpServletRequest adminRequest = request("/admin");
        AuthInterceptor.signIn(
                adminRequest, new SessionUser(1L, "demo.student", "Sinh viên", "STUDENT", "cs1"));
        MockHttpServletResponse adminResponse = new MockHttpServletResponse();
        assertFalse(interceptor.preHandle(adminRequest, adminResponse, new Object()));
        assertEquals("/access-denied", adminResponse.getRedirectedUrl());
    }

    @Test
    void supervisorCanUseCampusOperationsButNotAdminConfiguration() throws Exception {
        MockHttpServletRequest opsRequest = request("/ops");
        AuthInterceptor.signIn(
                opsRequest,
                new SessionUser(2L, "demo.supervisor", "Giám sát", "SUPERVISOR", "cs1"));
        assertTrue(interceptor.preHandle(opsRequest, new MockHttpServletResponse(), new Object()));

        MockHttpServletRequest adminRequest = request("/admin/services");
        AuthInterceptor.signIn(
                adminRequest,
                new SessionUser(2L, "demo.supervisor", "Giám sát", "SUPERVISOR", "cs1"));
        MockHttpServletResponse response = new MockHttpServletResponse();
        assertFalse(interceptor.preHandle(adminRequest, response, new Object()));
        assertEquals("/access-denied", response.getRedirectedUrl());
    }

    @Test
    void departmentManagerCanOpenScopedSupportQueueButNotCounterOperations() throws Exception {
        var queueRequest = request("/staff");
        AuthInterceptor.signIn(
                queueRequest,
                new SessionUser(
                        4L,
                        "demo.manager",
                        "Manager",
                        "DEPARTMENT_MANAGER",
                        "cs1",
                        "Phòng đào tạo"));
        assertTrue(
                interceptor.preHandle(queueRequest, new MockHttpServletResponse(), new Object()));

        var counterRequest = request("/staff/queue/call-next");
        AuthInterceptor.signIn(
                counterRequest,
                new SessionUser(
                        4L,
                        "demo.manager",
                        "Manager",
                        "DEPARTMENT_MANAGER",
                        "cs1",
                        "Phòng đào tạo"));
        var counterResponse = new MockHttpServletResponse();
        assertFalse(interceptor.preHandle(counterRequest, counterResponse, new Object()));
        assertEquals("/access-denied", counterResponse.getRedirectedUrl());
    }

    @Test
    void lecturerCanSeeOnlyTheirTeachingAreaAndRegistrarOwnsSchedulePlanning() throws Exception {
        var lecturerRequest = request("/lecturer/schedule");
        AuthInterceptor.signIn(
                lecturerRequest,
                new SessionUser(12L, "demo.lecturer", "Giảng viên", "LECTURER", "cs1"));
        assertTrue(
                interceptor.preHandle(
                        lecturerRequest, new MockHttpServletResponse(), new Object()));

        var lecturerAttendance = request("/lecturer/sessions/3/attendance");
        AuthInterceptor.signIn(
                lecturerAttendance,
                new SessionUser(12L, "demo.lecturer", "Giảng viên", "LECTURER", "cs1"));
        assertTrue(
                interceptor.preHandle(
                        lecturerAttendance, new MockHttpServletResponse(), new Object()));

        var lecturerRegistrar = request("/staff/academic-schedule");
        AuthInterceptor.signIn(
                lecturerRegistrar,
                new SessionUser(12L, "demo.lecturer", "Giảng viên", "LECTURER", "cs1"));
        var denied = new MockHttpServletResponse();
        assertFalse(interceptor.preHandle(lecturerRegistrar, denied, new Object()));
        assertEquals("/access-denied", denied.getRedirectedUrl());

        var registrarRequest = request("/staff/academic-schedule");
        AuthInterceptor.signIn(
                registrarRequest,
                new SessionUser(
                        4L,
                        "demo.manager",
                        "Quản lý đào tạo",
                        "DEPARTMENT_MANAGER",
                        "cs1",
                        "Phòng đào tạo"));
        assertTrue(
                interceptor.preHandle(
                        registrarRequest, new MockHttpServletResponse(), new Object()));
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
                interceptor.preHandle(
                        request("/services"), new MockHttpServletResponse(), new Object()));
        assertTrue(
                interceptor.preHandle(
                        request("/services/student-records"),
                        new MockHttpServletResponse(),
                        new Object()));
        assertTrue(
                interceptor.preHandle(
                        request("/home/about"), new MockHttpServletResponse(), new Object()));
        assertTrue(
                interceptor.preHandle(
                        request("/home/help"), new MockHttpServletResponse(), new Object()));
    }

    @Test
    void signInPreservesTheSelectedLanguageWhileRotatingTheSession() {
        MockHttpServletRequest request = request("/login");
        request.getSession(true)
                .setAttribute(SessionLocaleResolver.LOCALE_SESSION_ATTRIBUTE_NAME, Locale.ENGLISH);
        String oldSessionId = request.getSession(false).getId();

        AuthInterceptor.signIn(
                request, new SessionUser(1L, "demo.student", "Student", "STUDENT", "cs1"));

        assertFalse(oldSessionId.equals(request.getSession(false).getId()));
        assertEquals(
                Locale.ENGLISH,
                request.getSession(false)
                        .getAttribute(SessionLocaleResolver.LOCALE_SESSION_ATTRIBUTE_NAME));
    }

    private MockHttpServletRequest request(String path) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRequestURI(path);
        return request;
    }
}
