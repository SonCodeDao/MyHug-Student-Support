package edu.myhug.controller;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import edu.myhug.service.SupportCaseService;
import edu.myhug.web.AuthInterceptor;
import edu.myhug.web.SessionUser;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;

@Controller
@RequiredArgsConstructor
public class SupportChatController {
    private final SupportCaseService supportCases;
    private final edu.myhug.service.MessageAttachmentService attachments;

    @GetMapping({"/student/cases/{id}/chat", "/staff/cases/{id}/chat", "/admin/cases/{id}/chat"})
    public String chat(@PathVariable long id, HttpServletRequest request, Model model, RedirectAttributes flash) {
        SessionUser user = AuthInterceptor.current(request);
        boolean student = user.hasRole("STUDENT");
        boolean departmentReviewer = user.hasRole("DEPARTMENT_MANAGER");
        SupportCaseService.CaseThread thread;
        try {
            thread = student ? supportCases.threadForStudent(id, user) : supportCases.threadForStaff(id, user);
        } catch (IllegalArgumentException unavailable) {
            flash.addFlashAttribute("error", unavailable.getMessage());
            return "redirect:" + (student ? "/student/enquiries" : user.hasRole("ADMIN") ? "/admin/workspace" : "/staff/workspace");
        }
        var item = thread.supportCase();
        boolean active = !"RESOLVED".equals(item.getStatus()) && !"CLOSED".equals(item.getStatus());
        boolean staffCanReply = !student && !departmentReviewer && active && (item.getAssignee() == null
                || item.getAssignee().getAccountId().equals(user.accountId()));
        model.addAttribute("supportCase", item);
        model.addAttribute("messages", thread.messages());
        model.addAttribute("attachmentMap", attachments.summaries(thread.messages()));
        model.addAttribute("studentView", student);
        model.addAttribute("canReply", student ? active : staffCanReply);
        model.addAttribute("replyBlockedByOwner", !student && active && item.getAssignee() != null
                && !departmentReviewer && !item.getAssignee().getAccountId().equals(user.accountId()));
        model.addAttribute("departmentReviewer", departmentReviewer);
        model.addAttribute("chatBasePath", student ? "/student" : user.hasRole("ADMIN") ? "/admin" : "/staff");
        model.addAttribute("participantName", student
                ? (item.getAssignee() == null ? "Bộ phận hỗ trợ MyHug" : item.getAssignee().getFullName())
                : item.getStudent().getFullName());
        return "support/chat";
    }

    @PostMapping({"/student/cases/{id}/chat", "/staff/cases/{id}/chat", "/admin/cases/{id}/chat"})
    public String send(@PathVariable long id, @RequestParam(defaultValue = "") String body,
            @RequestParam(name = "attachments", required = false) java.util.List<MultipartFile> uploads,
            HttpServletRequest request,
            RedirectAttributes flash) {
        SessionUser user = AuthInterceptor.current(request);
        try {
            if (user.hasRole("STUDENT")) supportCases.replyAsStudent(id, body, uploads, user);
            else supportCases.replyAsStaff(id, body, uploads, user);
            flash.addFlashAttribute("success", "Đã gửi tin nhắn.");
        } catch (IllegalArgumentException error) {
            flash.addFlashAttribute("error", error.getMessage());
        }
        return "redirect:/" + (user.hasRole("STUDENT") ? "student" : user.hasRole("ADMIN") ? "admin" : "staff")
                + "/cases/" + id + "/chat";
    }
}
