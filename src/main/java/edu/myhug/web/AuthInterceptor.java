package edu.myhug.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.i18n.SessionLocaleResolver;

import java.io.IOException;
import java.util.Locale;
import java.util.Set;

@Component
public class AuthInterceptor implements HandlerInterceptor {
    private static final String SESSION_USER = "myhugUser";
    static final String REQUEST_ACCESS_RESULT = "myhugAccessResult";
    private static final Set<String> PUBLIC_EXACT =
            Set.of(
                    "/",
                    "/home/index",
                    "/home/about",
                    "/home/help",
                    "/about",
                    "/help",
                    "/login",
                    "/logout",
                    "/error",
                    "/queue/board",
                    "/queue/lookup",
                    "/health",
                    "/access-denied");

    @Override
    public boolean preHandle(
            HttpServletRequest request, HttpServletResponse response, Object handler)
            throws IOException {
        String path = request.getRequestURI();
        if (isPublic(path)
                || inArea(path, "/services")
                || inArea(path, "/university")
                || isStatic(path)) {
            request.setAttribute(REQUEST_ACCESS_RESULT, "ALLOWED");
            return true;
        }

        HttpSession session = request.getSession(false);
        SessionUser user =
                session == null ? null : (SessionUser) session.getAttribute(SESSION_USER);
        if (path.equals("/queue/kiosk") || path.startsWith("/queue/ticket/")) {
            request.setAttribute(REQUEST_ACCESS_RESULT, "ALLOWED");
            return true;
        }

        if (user == null) {
            request.setAttribute(REQUEST_ACCESS_RESULT, "BLOCKED");
            String target =
                    path + (request.getQueryString() == null ? "" : "?" + request.getQueryString());
            response.sendRedirect(request.getContextPath() + "/login?next=" + encodePath(target));
            return false;
        }

        if (allowed(path, user)) {
            request.setAttribute(REQUEST_ACCESS_RESULT, "ALLOWED");
            return true;
        }
        if (isProtectedArea(path)) {
            request.setAttribute(REQUEST_ACCESS_RESULT, "BLOCKED");
            response.sendRedirect(request.getContextPath() + "/access-denied");
            return false;
        }
        request.setAttribute(REQUEST_ACCESS_RESULT, "ALLOWED");
        return true;
    }

    private boolean isPublic(String path) {
        return PUBLIC_EXACT.contains(path);
    }

    private boolean allowed(String path, SessionUser user) {
        String role = user.role();
        if (role == null) return false;
        if (inArea(path, "/staff/academic-changes")) return user.canReviewAcademicChanges();
        String normalized = role.toUpperCase(Locale.ROOT);
        if (inArea(path, "/notifications")) return true;
        if (inArea(path, "/student") || inArea(path, "/assistant"))
            return normalized.equals("STUDENT");
        if (normalized.equals("ADMIN")) return true;
        if (inArea(path, "/lecturer")) return normalized.equals("LECTURER");
        if (inArea(path, "/staff/academic-schedule")) return user.canReviewAcademicChanges();
        if (inArea(path, "/admin")) return false;
        if (inArea(path, "/ops")) return normalized.equals("SUPERVISOR");
        if (inArea(path, "/staff")) {
            if (normalized.equals("DEPARTMENT_MANAGER")) {
                return path.equals("/staff")
                        || path.equals("/staff/workspace")
                        || path.startsWith("/staff/applications/")
                        || path.equals("/staff/cases/review")
                        || path.matches(
                                "/staff/cases/[0-9]+(?:/chat|/review|/restriction(?:/[0-9]+/revoke)?)?")
                        || path.matches("/staff/messages/attachments/[0-9]+");
            }
            return normalized.equals("STAFF") || normalized.equals("SUPERVISOR");
        }
        return true;
    }

    private boolean isProtectedArea(String path) {
        return inArea(path, "/admin")
                || inArea(path, "/ops")
                || inArea(path, "/staff")
                || inArea(path, "/student")
                || inArea(path, "/assistant")
                || inArea(path, "/lecturer")
                || inArea(path, "/notifications");
    }

    private boolean inArea(String path, String area) {
        return path.equals(area) || path.startsWith(area + "/");
    }

    private boolean isStatic(String path) {
        return path.startsWith("/css/")
                || path.startsWith("/js/")
                || path.startsWith("/images/")
                || path.startsWith("/webjars/")
                || path.equals("/favicon.ico");
    }

    private String encodePath(String value) {
        return java.net.URLEncoder.encode(value, java.nio.charset.StandardCharsets.UTF_8);
    }

    public static SessionUser current(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        return session == null ? null : (SessionUser) session.getAttribute(SESSION_USER);
    }

    public static void signIn(HttpServletRequest request, SessionUser user) {
        HttpSession prior = request.getSession(false);
        Locale selectedLocale =
                prior == null
                        ? null
                        : (Locale)
                                prior.getAttribute(
                                        SessionLocaleResolver.LOCALE_SESSION_ATTRIBUTE_NAME);
        if (prior != null) prior.invalidate();
        HttpSession authenticated = request.getSession(true);
        authenticated.setAttribute(SESSION_USER, user);
        if (selectedLocale != null) {
            authenticated.setAttribute(
                    SessionLocaleResolver.LOCALE_SESSION_ATTRIBUTE_NAME, selectedLocale);
        }
    }

    public static void signOut(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) session.invalidate();
    }
}
