package edu.myhug.web;

import edu.myhug.service.AuditLogService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
@RequiredArgsConstructor
public class RequestLogInterceptor implements HandlerInterceptor {
    private final AuditLogService auditLogService;

    @Override
    public void afterCompletion(
            HttpServletRequest request,
            HttpServletResponse response,
            Object handler,
            Exception exception) {
        Object accessResult = request.getAttribute(AuthInterceptor.REQUEST_ACCESS_RESULT);
        String result =
                "BLOCKED".equals(accessResult)
                        ? "BLOCKED"
                        : exception != null
                                ? "ERROR"
                                : response.getStatus() >= 400 ? "BLOCKED" : "ALLOWED";
        try {
            auditLogService.record(
                    AuthInterceptor.current(request),
                    request.getRequestURI(),
                    request.getMethod(),
                    result);
        } catch (RuntimeException ignored) {
            // Request logs must not turn a successfully handled request into a failure.
        }
    }
}
