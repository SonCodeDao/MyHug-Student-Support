package edu.myhug.controller;

import edu.myhug.service.AuthenticationService;
import edu.myhug.web.AuthInterceptor;
import edu.myhug.web.SessionUser;

import jakarta.servlet.http.HttpServletRequest;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.Map;

@Controller
@RequiredArgsConstructor
public class LoginController {
    private final AuthenticationService authenticationService;

    @GetMapping("/login")
    public String login(@RequestParam(required = false) String next, Model model) {
        model.addAttribute("next", safeNext(next));
        model.addAttribute(
                "demoAccounts",
                Map.of(
                        "Sinh viên", "demo.student / student123",
                        "Giảng viên", "demo.lecturer / lecturer123",
                        "Nhân viên", "demo.staff / staff123",
                        "Giám sát", "demo.supervisor / supervisor123",
                        "Quản trị", "demo.admin / admin123"));
        return "login";
    }

    @PostMapping("/login")
    public String authenticate(
            @RequestParam String username,
            @RequestParam String password,
            @RequestParam(required = false) String next,
            HttpServletRequest request,
            RedirectAttributes redirectAttributes) {
        SessionUser user = authenticationService.authenticate(username, password);
        if (user == null) {
            redirectAttributes.addFlashAttribute(
                    "loginError", "Tên đăng nhập hoặc mật khẩu chưa đúng.");
            redirectAttributes.addFlashAttribute("oldUsername", username);
            return "redirect:/login";
        }
        AuthInterceptor.signIn(request, user);
        return "redirect:" + (safeNext(next) == null ? dashboardFor(user.role()) : safeNext(next));
    }

    @PostMapping("/logout")
    public String logout(HttpServletRequest request) {
        AuthInterceptor.signOut(request);
        return "redirect:/";
    }

    @GetMapping("/access-denied")
    public String denied() {
        return "access-denied";
    }

    private String dashboardFor(String role) {
        return switch (role.toUpperCase()) {
            case "ADMIN" -> "/admin/workspace";
            case "LECTURER" -> "/lecturer/schedule";
            case "STAFF", "SUPERVISOR", "DEPARTMENT_MANAGER" -> "/staff/workspace";
            default -> "/student";
        };
    }

    private String safeNext(String next) {
        if (next == null || !next.startsWith("/") || next.startsWith("//") || next.contains("\\"))
            return null;
        return next;
    }
}
