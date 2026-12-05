package edu.myhug.controller;

import edu.myhug.dto.ChatMessageForm;
import edu.myhug.repository.*;
import edu.myhug.service.*;
import edu.myhug.web.*;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

import lombok.RequiredArgsConstructor;

import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.http.*;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

@Controller
@RequestMapping("/assistant")
@RequiredArgsConstructor
public class AssistantController {
    private final ChatService chatService;
    private final ConversationRepository conversations;
    private final KnowledgeArticleRepository articles;
    private final AssistantService assistantService;
    private final ThreadPoolTaskExecutor chatExecutor;
    private final PortalText text;
    private final AssistantConversationService assistantConversations;
    private final MessageAttachmentService messageAttachments;

    @GetMapping
    public String chat(
            @RequestParam(required = false) Long conversationId,
            HttpServletRequest request,
            Model model) {
        var user = AuthInterceptor.current(request);
        model.addAttribute("form", new ChatMessageForm());
        model.addAttribute(
                "conversations",
                conversations
                        .findByStudent_AccountIdAndSupportCaseIsNullAndStatusNotOrderByUpdatedAtDesc(
                                user.accountId(), "ARCHIVED"));
        model.addAttribute("articles", articles.findByStatusOrderByTopicAscTitleAsc("PUBLISHED"));
        model.addAttribute("geminiConfigured", assistantService.isGeminiConfigured());
        List<edu.myhug.domain.Message> history = List.of();
        if (conversationId != null) {
            try {
                history = chatService.history(conversationId, user);
                model.addAttribute("activeConversationId", conversationId);
            } catch (IllegalArgumentException ignored) {
                model.addAttribute(
                        "chatError",
                        text.t("Không tìm thấy hội thoại của bạn.", "Conversation not found."));
            }
        }
        model.addAttribute("messages", history);
        model.addAttribute("attachmentMap", messageAttachments.summaries(history));
        var sourceMap = new HashMap<Long, List<ChatService.Source>>();
        for (var message : history) {
            var links = new ArrayList<ChatService.Source>();
            links.addAll(ChatSourceLinks.decode(message.getSourceLinks()));
            if (links.isEmpty() && message.getSourceArticleIds() != null) {
                var ids =
                        Arrays.stream(message.getSourceArticleIds().split(","))
                                .filter(s -> s.matches("[0-9]+"))
                                .limit(6)
                                .map(Long::valueOf)
                                .toList();
                links.addAll(
                        articles.findAllById(ids).stream()
                                .map(
                                        a ->
                                                new ChatService.Source(
                                                        a.getTitle(),
                                                        edu.myhug.campus.service.SchoolSourceLinks
                                                                .url(a)))
                                .toList());
            }
            if (Set.of("ACADEMIC", "GEMINI_ACADEMIC")
                            .contains(message.getProvider() == null ? "" : message.getProvider())
                    && links.stream().noneMatch(s -> s.url().startsWith("/student/applications")))
                links.add(
                        new ChatService.Source(
                                "Học vụ MyHug · dữ liệu của bạn", "/student/academics"));
            if (!links.isEmpty()) sourceMap.put(message.getMessageId(), links);
        }
        model.addAttribute("messageSources", sourceMap);
        if (!history.isEmpty() && history.get(history.size() - 1).getSenderRole().equals("STUDENT"))
            model.addAttribute("pendingQuestion", history.get(history.size() - 1));
        return "student/assistant";
    }

    @PostMapping("/conversation/{conversationId}/delete")
    public String deleteConversation(
            @PathVariable long conversationId,
            HttpServletRequest request,
            RedirectAttributes flash) {
        try {
            assistantConversations.deleteOne(conversationId, AuthInterceptor.current(request));
            flash.addFlashAttribute(
                    "success", text.t("Đã xóa hội thoại.", "Conversation deleted."));
        } catch (IllegalArgumentException error) {
            flash.addFlashAttribute(
                    "error",
                    text.t("Không tìm thấy hội thoại của bạn.", "Conversation not found."));
        }
        return "redirect:/assistant";
    }

    @PostMapping("/conversations/delete")
    public String deleteAllConversations(HttpServletRequest request, RedirectAttributes flash) {
        int deleted = assistantConversations.deleteAll(AuthInterceptor.current(request));
        flash.addFlashAttribute(
                "success",
                text.t(
                        "Đã xóa " + deleted + " hội thoại.",
                        "Deleted " + deleted + " conversations."));
        return "redirect:/assistant";
    }

    @PostMapping(value = "/message/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @ResponseBody
    public ResponseEntity<SseEmitter> stream(
            @Valid ChatMessageForm form, BindingResult binding, HttpServletRequest request) {
        var emitter = new SseEmitter(30000L);
        var user = AuthInterceptor.current(request);
        var locale = LocaleContextHolder.getLocale();
        var closed = new AtomicBoolean(false);
        emitter.onCompletion(() -> closed.set(true));
        emitter.onError(error -> closed.set(true));
        emitter.onTimeout(
                () -> {
                    if (!closed.get()) {
                        try {
                            event(
                                    emitter,
                                    "failure",
                                    Map.of(
                                            "code",
                                            "TIMEOUT",
                                            "message",
                                            failure("TIMEOUT"),
                                            "retryable",
                                            true));
                        } catch (RuntimeException ignored) {
                        }
                        emitter.complete();
                    }
                });
        if (binding.hasErrors()) {
            event(
                    emitter,
                    "failure",
                    Map.of(
                            "code",
                            "VALIDATION",
                            "message",
                            binding.getFieldError().getDefaultMessage(),
                            "retryable",
                            false));
            emitter.complete();
        } else {
            try {
                chatExecutor.execute(
                        () -> {
                            LocaleContextHolder.setLocale(locale);
                            try {
                                var result =
                                        chatService.send(
                                                form,
                                                user,
                                                prepared ->
                                                        event(
                                                                emitter,
                                                                "started",
                                                                Map.of(
                                                                        "conversationId",
                                                                        prepared.conversationId(),
                                                                        "title",
                                                                        prepared.title(),
                                                                        "userMessageId",
                                                                        prepared.userMessageId(),
                                                                        "safeMessage",
                                                                        prepared.question(),
                                                                        "attachments",
                                                                        prepared.attachments())),
                                                delta -> {
                                                    if (closed.get())
                                                        throw new IllegalStateException(
                                                                "Client disconnected");
                                                    event(emitter, "delta", Map.of("text", delta));
                                                });
                                event(emitter, "done", result);
                                emitter.complete();
                            } catch (AssistantUnavailableException error) {
                                if (!closed.get()) {
                                    event(
                                            emitter,
                                            "failure",
                                            Map.of(
                                                    "code",
                                                    error.code(),
                                                    "message",
                                                    failure(error.code()),
                                                    "retryable",
                                                    !Set.of("AUTH", "DISABLED", "IN_PROGRESS")
                                                            .contains(error.code())));
                                    emitter.complete();
                                }
                            } catch (IllegalArgumentException error) {
                                if (!closed.get()) {
                                    event(
                                            emitter,
                                            "failure",
                                            Map.of(
                                                    "code",
                                                    "VALIDATION",
                                                    "message",
                                                    error.getMessage(),
                                                    "retryable",
                                                    false));
                                    emitter.complete();
                                }
                            } catch (RuntimeException error) {
                                if (!closed.get()) {
                                    try {
                                        event(
                                                emitter,
                                                "failure",
                                                Map.of(
                                                        "code",
                                                        "NETWORK",
                                                        "message",
                                                        failure("NETWORK"),
                                                        "retryable",
                                                        true));
                                        emitter.complete();
                                    } catch (RuntimeException ignored) {
                                        emitter.completeWithError(error);
                                    }
                                }
                            } finally {
                                LocaleContextHolder.resetLocaleContext();
                            }
                        });
            } catch (org.springframework.core.task.TaskRejectedException full) {
                event(
                        emitter,
                        "failure",
                        Map.of("code", "BUSY", "message", failure("BUSY"), "retryable", true));
                emitter.complete();
            }
        }
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .header("X-Accel-Buffering", "no")
                .body(emitter);
    }

    @PostMapping("/message")
    public String send(
            @Valid ChatMessageForm form,
            BindingResult binding,
            HttpServletRequest request,
            RedirectAttributes flash) {
        if (binding.hasErrors()) {
            flash.addFlashAttribute("chatError", binding.getFieldError().getDefaultMessage());
            return "redirect:/assistant";
        }
        var id = new AtomicReference<Long>(form.getConversationId());
        try {
            var result =
                    chatService.send(
                            form,
                            AuthInterceptor.current(request),
                            p -> id.set(p.conversationId()),
                            ignored -> {});
            return "redirect:/assistant?conversationId=" + result.conversationId();
        } catch (AssistantUnavailableException error) {
            flash.addFlashAttribute("chatError", failure(error.code()));
        } catch (IllegalArgumentException error) {
            flash.addFlashAttribute("chatError", error.getMessage());
        }
        return "redirect:/assistant" + (id.get() == null ? "" : "?conversationId=" + id.get());
    }

    private void event(SseEmitter emitter, String name, Object data) {
        try {
            emitter.send(SseEmitter.event().name(name).data(data, MediaType.APPLICATION_JSON));
        } catch (IOException error) {
            throw new IllegalStateException("Chat connection closed", error);
        }
    }

    private String failure(String code) {
        return switch (code) {
            case "TIMEOUT" ->
                    text.t(
                            "Google chưa phản hồi kịp. Câu hỏi của bạn đã được giữ lại, hãy thử"
                                    + " lại.",
                            "Google took too long to respond. Your question is saved; please"
                                    + " retry.");
            case "BUSY" ->
                    text.t(
                            "Gemini đang bận. Bạn có thể thử lại sau vài giây.",
                            "Gemini is busy. Please retry in a few seconds.");
            case "QUOTA" ->
                    text.t(
                            "Gemini đã chạm giới hạn lượt gọi. Chờ một lúc hoặc liên hệ quản trị.",
                            "Gemini has reached its request limit. Please wait or contact an"
                                    + " administrator.");
            case "AUTH" ->
                    text.t(
                            "Kết nối Gemini cần được quản trị kiểm tra key và quyền truy cập.",
                            "An administrator needs to check the Gemini key and access.");
            case "BLOCKED" ->
                    text.t(
                            "Gemini không thể trả lời nội dung này. Bạn thử diễn đạt lại nhé.",
                            "Gemini could not answer this request. Please rephrase it.");
            case "IN_PROGRESS" ->
                    text.t(
                            "Bạn đang có một câu hỏi chờ trả lời ở phiên khác.",
                            "You already have a request in progress in another session.");
            case "DISABLED" ->
                    text.t("Tích hợp Gemini đang tắt.", "Gemini integration is disabled.");
            default ->
                    text.t(
                            "Kết nối Google bị gián đoạn. Câu hỏi đã được giữ lại, bạn có thể thử"
                                    + " lại.",
                            "The Google connection was interrupted. Your question is saved; you can"
                                    + " retry.");
        };
    }
}
