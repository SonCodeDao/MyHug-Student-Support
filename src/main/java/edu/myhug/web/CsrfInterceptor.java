package edu.myhug.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

@Component
public class CsrfInterceptor implements HandlerInterceptor {
    @Override
    public boolean preHandle(
            HttpServletRequest request, HttpServletResponse response, Object handler)
            throws IOException {
        String method = request.getMethod();
        if (!(method.equals("POST")
                || method.equals("PUT")
                || method.equals("PATCH")
                || method.equals("DELETE"))) {
            return true;
        }

        var session = request.getSession(false);
        Object expectedValue =
                session == null ? null : session.getAttribute(CsrfTokenSupport.SESSION_KEY);
        String supplied = request.getParameter("_csrf");
        if (expectedValue instanceof String expected
                && supplied != null
                && MessageDigest.isEqual(
                        expected.getBytes(StandardCharsets.UTF_8),
                        supplied.getBytes(StandardCharsets.UTF_8))) {
            return true;
        }
        response.sendError(
                HttpServletResponse.SC_FORBIDDEN,
                "Biểu mẫu đã hết hạn. Tải lại trang rồi thử lại.");
        return false;
    }
}
