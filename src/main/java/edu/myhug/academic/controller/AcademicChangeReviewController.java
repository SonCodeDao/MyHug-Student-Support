package edu.myhug.academic.controller;

import edu.myhug.academic.service.AcademicRegistrationService;
import edu.myhug.web.AuthInterceptor;

import jakarta.servlet.http.HttpServletRequest;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/staff/academic-changes")
@RequiredArgsConstructor
public class AcademicChangeReviewController {
    private final AcademicRegistrationService registrations;

    @GetMapping
    public String list(HttpServletRequest request, Model model) {
        var user = AuthInterceptor.current(request);
        model.addAttribute("requests", registrations.pendingChanges(user));
        return "staff/academic-changes";
    }

    @PostMapping("/{id}/decision")
    public String decide(
            @PathVariable long id,
            @RequestParam boolean approve,
            @RequestParam String note,
            HttpServletRequest request,
            RedirectAttributes flash) {
        try {
            registrations.decide(id, approve, note, AuthInterceptor.current(request));
            flash.addFlashAttribute(
                    "success",
                    approve
                            ? "Đã duyệt đổi lớp và cập nhật đăng ký."
                            : "Đã từ chối yêu cầu đổi lớp.");
        } catch (IllegalArgumentException invalid) {
            flash.addFlashAttribute("error", invalid.getMessage());
        }
        return "redirect:/staff/academic-changes";
    }
}
