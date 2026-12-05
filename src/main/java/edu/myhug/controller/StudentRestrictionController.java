package edu.myhug.controller;

import edu.myhug.service.StudentRestrictionService;
import edu.myhug.web.AuthInterceptor;

import jakarta.servlet.http.HttpServletRequest;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping({"/staff/cases/{caseId}", "/admin/cases/{caseId}"})
@RequiredArgsConstructor
public class StudentRestrictionController {
    private final StudentRestrictionService service;

    @PostMapping("/restriction")
    public String restrict(
            @PathVariable long caseId,
            @RequestParam int durationDays,
            @RequestParam String reason,
            HttpServletRequest request,
            RedirectAttributes flash) {
        String base = request.getRequestURI().startsWith("/admin/") ? "/admin" : "/staff";
        try {
            service.restrictForCase(caseId, durationDays, reason, AuthInterceptor.current(request));
            flash.addFlashAttribute(
                    "success", "Đã áp dụng hạn chế tạm thời và thông báo cho sinh viên.");
        } catch (IllegalArgumentException error) {
            flash.addFlashAttribute("error", error.getMessage());
        }
        return "redirect:" + base + "/cases/" + caseId;
    }

    @PostMapping("/restriction/{restrictionId}/revoke")
    public String revoke(
            @PathVariable long caseId,
            @PathVariable long restrictionId,
            HttpServletRequest request,
            RedirectAttributes flash) {
        String base = request.getRequestURI().startsWith("/admin/") ? "/admin" : "/staff";
        try {
            service.revokeForCase(caseId, restrictionId, AuthInterceptor.current(request));
            flash.addFlashAttribute("success", "Đã gỡ hạn chế và thông báo cho sinh viên.");
        } catch (IllegalArgumentException error) {
            flash.addFlashAttribute("error", error.getMessage());
        }
        return "redirect:" + base + "/cases/" + caseId;
    }
}
