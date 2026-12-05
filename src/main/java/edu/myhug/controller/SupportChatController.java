package edu.myhug.controller;

import edu.myhug.service.SupportCaseService;
import edu.myhug.web.AuthInterceptor;
import edu.myhug.web.SessionUser;

import jakarta.servlet.http.HttpServletRequest;

import lombok.RequiredArgsConstructor;

import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.format.DateTimeFormatter;
import java.util.List;

@Controller
@RequiredArgsConstructor
public class SupportChatController {
    private static final DateTimeFormatter CHAT_TIME =
            DateTimeFormatter.ofPattern("dd/MM/yyyy '·' HH:mm");
    private final SupportCaseService supportCases;
    private final edu.myhug.service.MessageAttachmentService attachments;

    @GetMapping({"/student/cases/{id}/chat", "/staff/cases/{id}/chat", "/admin/cases/{id}/chat"})
    public String chat(
            @PathVariable long id,
            HttpServletRequest request,
            Model model,
            RedirectAttributes flash) {
        SessionUser user = AuthInterceptor.current(request);
        boolean student = user.hasRole("STUDENT");
        boolean departmentReviewer = user.hasRole("DEPARTMENT_MANAGER");
        SupportCaseService.CaseThread thread;
        try {
            supportCases.markMessagesSeen(id, user, student);
            thread =
                    student
                            ? supportCases.threadForStudent(id, user)
                            : supportCases.threadForStaff(id, user);
        } catch (IllegalArgumentException unavailable) {
            flash.addFlashAttribute("error", unavailable.getMessage());
            return "redirect:"
                    + (student
                            ? "/student/enquiries"
                            : user.hasRole("ADMIN") ? "/admin/workspace" : "/staff/workspace");
        }
        var item = thread.supportCase();
        boolean active = !"RESOLVED".equals(item.getStatus()) && !"CLOSED".equals(item.getStatus());
        boolean staffCanReply =
                !student
                        && !departmentReviewer
                        && active
                        && (item.getAssignee() == null
                                || item.getAssignee().getAccountId().equals(user.accountId()));
        model.addAttribute("supportCase", item);
        model.addAttribute("messages", thread.messages());
        model.addAttribute("attachmentMap", attachments.summaries(thread.messages()));
        model.addAttribute("studentView", student);
        model.addAttribute("canReply", student ? active : staffCanReply);
        model.addAttribute(
                "replyBlockedByOwner",
                !student
                        && active
                        && item.getAssignee() != null
                        && !departmentReviewer
                        && !item.getAssignee().getAccountId().equals(user.accountId()));
        model.addAttribute("departmentReviewer", departmentReviewer);
        model.addAttribute(
                "chatBasePath", student ? "/student" : user.hasRole("ADMIN") ? "/admin" : "/staff");
        model.addAttribute(
                "participantName",
                student
                        ? (item.getAssignee() == null
                                ? "Bộ phận hỗ trợ MyHug"
                                : item.getAssignee().getFullName())
                        : item.getStudent().getFullName());
        return "support/chat";
    }

    @GetMapping(
            value = {
                "/student/cases/{id}/chat/updates",
                "/staff/cases/{id}/chat/updates",
                "/admin/cases/{id}/chat/updates"
            },
            produces = "application/json")
    @ResponseBody
    public ResponseEntity<ChatUpdates> updates(
            @PathVariable long id,
            @RequestParam(defaultValue = "0") long afterMessageId,
            HttpServletRequest request) {
        SessionUser user = AuthInterceptor.current(request);
        boolean student = user.hasRole("STUDENT");
        try {
            supportCases.markMessagesSeen(id, user, student);
            var thread =
                    student
                            ? supportCases.threadForStudent(id, user)
                            : supportCases.threadForStaff(id, user);
            var newMessages =
                    thread.messages().stream()
                            .filter(
                                    message ->
                                            message.getMessageId() != null
                                                    && message.getMessageId()
                                                            > Math.max(0, afterMessageId))
                            .toList();
            var files = attachments.summaries(newMessages);
            var response =
                    newMessages.stream()
                            .map(
                                    message ->
                                            new LiveMessage(
                                                    message.getMessageId(),
                                                    message.getSenderRole(),
                                                    senderName(
                                                            message.getSenderRole(),
                                                            thread.supportCase()),
                                                    message.getBody() == null
                                                            ? ""
                                                            : message.getBody(),
                                                    message.getCreatedAt() == null
                                                            ? ""
                                                            : CHAT_TIME.format(
                                                                    message.getCreatedAt()),
                                                    files.getOrDefault(
                                                            message.getMessageId(), List.of())))
                            .toList();
            String ownRole = student ? "STUDENT" : "STAFF";
            var seen =
                    thread.messages().stream()
                            .filter(
                                    message ->
                                            ownRole.equals(message.getSenderRole())
                                                    && message.getReadAt() != null)
                            .map(
                                    message ->
                                            new SeenReceipt(
                                                    message.getMessageId(),
                                                    CHAT_TIME.format(message.getReadAt())))
                            .toList();
            return ResponseEntity.ok(new ChatUpdates(response, seen));
        } catch (IllegalArgumentException unavailable) {
            return ResponseEntity.notFound().build();
        }
    }

    private String senderName(String role, edu.myhug.domain.SupportCase supportCase) {
        return switch (role) {
            case "STUDENT" -> supportCase.getStudent().getFullName();
            case "STAFF" ->
                    supportCase.getAssignee() == null
                            ? "Nhân viên MyHug"
                            : supportCase.getAssignee().getFullName();
            default -> "Cập nhật hệ thống";
        };
    }

    public record ChatUpdates(List<LiveMessage> messages, List<SeenReceipt> seenMessages) {}

    public record SeenReceipt(Long messageId, String readAt) {}

    public record LiveMessage(
            Long messageId,
            String senderRole,
            String senderName,
            String body,
            String createdAt,
            List<edu.myhug.service.MessageAttachmentService.AttachmentView> attachments) {}

    @PostMapping({"/student/cases/{id}/chat", "/staff/cases/{id}/chat", "/admin/cases/{id}/chat"})
    public String send(
            @PathVariable long id,
            @RequestParam(defaultValue = "") String body,
            @RequestParam(name = "attachments", required = false)
                    java.util.List<MultipartFile> uploads,
            HttpServletRequest request,
            RedirectAttributes flash) {
        SessionUser user = AuthInterceptor.current(request);
        try {
            if (user.hasRole("STUDENT")) supportCases.replyAsStudent(id, body, uploads, user);
            else supportCases.replyAsStaff(id, body, uploads, user);
        } catch (IllegalArgumentException error) {
            flash.addFlashAttribute("error", error.getMessage());
        }
        return "redirect:/"
                + (user.hasRole("STUDENT") ? "student" : user.hasRole("ADMIN") ? "admin" : "staff")
                + "/cases/"
                + id
                + "/chat";
    }
}
