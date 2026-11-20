package edu.timeless.web;

import java.util.UUID;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

final class CsrfTokenSupport {
    static final String SESSION_KEY = "timeLessCsrfToken";

    private CsrfTokenSupport() { }

    static String get(HttpServletRequest request) {
        HttpSession session = request.getSession(true);
        synchronized (session) {
            Object value = session.getAttribute(SESSION_KEY);
            if (value instanceof String token && !token.isBlank()) return token;
            String token = UUID.randomUUID().toString() + UUID.randomUUID();
            session.setAttribute(SESSION_KEY, token);
            return token;
        }
    }
}
