package edu.myhug.controller;

import edu.myhug.repository.NotificationRepository;
import edu.myhug.web.AuthInterceptor;
import edu.myhug.web.SessionUser;

import jakarta.servlet.http.HttpServletRequest;

import lombok.RequiredArgsConstructor;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.LocalDateTime;
import java.util.regex.Pattern;

@Controller
@RequiredArgsConstructor
public class NotificationController {
    private static final Pattern INTERNAL_PATH =
            Pattern.compile("^/(?:student|staff|admin|ops)/[A-Za-z0-9/_?=&.-]*$");
    private final NotificationRepository notifications;

    @GetMapping("/notifications")
    public String inbox(
            @RequestParam(defaultValue = "0") int page, HttpServletRequest request, Model model) {
        SessionUser user = AuthInterceptor.current(request);
        var result =
                notifications.findByAccount_AccountIdOrderByCreatedAtDesc(
                        user.accountId(), PageRequest.of(Math.max(0, page), 20));
        model.addAttribute("notifications", result.getContent());
        model.addAttribute("notificationPage", result);
        model.addAttribute(
                "unreadNotificationCount",
                notifications.countByAccount_AccountIdAndReadAtIsNull(user.accountId()));
        return "portal/notifications";
    }

    @PostMapping("/notifications/read-all")
    public String readAll(HttpServletRequest request) {
        notifications.markAllRead(
                AuthInterceptor.current(request).accountId(), LocalDateTime.now());
        return "redirect:/notifications";
    }

    @PostMapping("/notifications/{id}/open")
    public String open(@PathVariable Long id, HttpServletRequest request) {
        SessionUser user = AuthInterceptor.current(request);
        var note =
                notifications
                        .findByNotificationIdAndAccount_AccountId(id, user.accountId())
                        .orElse(null);
        if (note == null) return "redirect:/notifications";
        if (note.getReadAt() == null) note.setReadAt(LocalDateTime.now());
        notifications.save(note);
        return "redirect:" + safeAction(note.getActionUrl(), user);
    }

    private String safeAction(String action, SessionUser user) {
        if (action == null
                || action.isBlank()
                || !INTERNAL_PATH.matcher(action).matches()
                || action.startsWith("//")
                || action.contains("..")) return "/notifications";
        String path = action.split("\\?", 2)[0];
        if (user.hasRole("STUDENT"))
            return path.startsWith("/student/") ? action : "/notifications";
        if (user.hasRole("DEPARTMENT_MANAGER")) {
            return path.equals("/staff/workspace")
                            || path.matches(
                                    "/staff/cases/(?:[1-9][0-9]*(?:/chat|/restriction"
                                            + "(?:/[1-9][0-9]*/revoke)?)?|review)")
                            || path.matches("/staff/applications/[1-9][0-9]*")
                    ? action
                    : "/notifications";
        }
        if (user.hasRole("ADMIN"))
            return path.startsWith("/admin/") || path.startsWith("/staff/")
                    ? action
                    : "/notifications";
        if (user.hasRole("SUPERVISOR"))
            return path.startsWith("/staff/") || path.startsWith("/ops/")
                    ? action
                    : "/notifications";
        if (user.hasRole("STAFF")) return path.startsWith("/staff/") ? action : "/notifications";
        return "/notifications";
    }
}
