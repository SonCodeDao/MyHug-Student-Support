package edu.myhug.service;

import edu.myhug.domain.*;
import edu.myhug.dto.ChatMessageForm;
import edu.myhug.repository.*;
import edu.myhug.web.SessionUser;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ChatPersistenceService {
    private final ConversationRepository conversations;
    private final MessageRepository messages;
    private final AccountRepository accounts;
    private final MessageAttachmentService attachmentService;

    @Transactional
    public Prepared prepare(ChatMessageForm form, SessionUser user) {
        var account =
                accounts.findById(user.accountId())
                        .filter(a -> a.isActive() && "STUDENT".equals(a.getRole()))
                        .orElseThrow(
                                () ->
                                        new IllegalArgumentException(
                                                "Tài khoản không còn hoạt động."));
        List<MultipartFile> uploads =
                form.getAttachments() == null ? List.of() : form.getAttachments();
        boolean hasFiles = uploads.stream().anyMatch(file -> file != null && !file.isEmpty());
        String question =
                form.getMessage() == null
                        ? ""
                        : edu.myhug.academic.service.SchoolQuestionPolicy.scrubSecrets(
                                form.getMessage().trim());
        if (question.isBlank() && !hasFiles)
            throw new IllegalArgumentException("Nhập câu hỏi hoặc đính kèm ít nhất một tệp.");
        if (question.isBlank()) question = "Bạn xem giúp nội dung tệp đính kèm này.";
        if (question.length() > 1200)
            throw new IllegalArgumentException("Câu hỏi tối đa 1.200 ký tự.");
        Conversation conversation;
        List<Message> previous;
        if (form.getConversationId() == null) {
            if (form.getRetryMessageId() != null)
                throw new IllegalArgumentException("Không tìm thấy câu hỏi để thử lại.");
            conversation = new Conversation();
            conversation.setStudent(account);
            conversation.setStatus("ACTIVE");
            String title = question.replaceAll("\\s+", " ");
            conversation.setTitle(title.length() > 120 ? title.substring(0, 117) + "..." : title);
            conversation.setCreatedAt(LocalDateTime.now());
            previous = List.of();
        } else {
            conversation =
                    conversations
                            .findById(form.getConversationId())
                            .filter(c -> c.getStudent().getAccountId().equals(user.accountId()))
                            .filter(c -> !c.getStatus().equals("ARCHIVED"))
                            .orElseThrow(
                                    () ->
                                            new IllegalArgumentException(
                                                    "Không tìm thấy hội thoại của bạn."));
            if (conversation.getSupportCase() != null)
                throw new IllegalArgumentException(
                        "Hội thoại đã chuyển cho nhân viên. Tiếp tục trao đổi trong mục Yêu cầu hỗ"
                                + " trợ.");
            previous =
                    messages.findByConversation_ConversationIdOrderByCreatedAtAsc(
                            conversation.getConversationId());
        }
        conversation.setUpdatedAt(LocalDateTime.now());
        conversations.save(conversation);
        Message student;
        List<GeminiAssistantClient.Attachment> modelAttachments;
        if (form.getRetryMessageId() != null) {
            if (previous.isEmpty())
                throw new IllegalArgumentException("Không có câu hỏi để thử lại.");
            student = previous.get(previous.size() - 1);
            if (!student.getMessageId().equals(form.getRetryMessageId())
                    || !student.getSenderRole().equals("STUDENT")
                    || !student.getBody().equals(question))
                throw new IllegalArgumentException(
                        "Câu hỏi đã được trả lời hoặc hội thoại đã thay đổi. Tải lại trang.");
            previous = previous.subList(0, previous.size() - 1);
            if (hasFiles) attachmentService.save(student, uploads);
            modelAttachments = attachmentService.forMessage(student.getMessageId());
        } else {
            student = new Message();
            student.setConversation(conversation);
            student.setSenderRole("STUDENT");
            student.setBody(question);
            student.setCreatedAt(LocalDateTime.now());
            messages.save(student);
            modelAttachments = attachmentService.save(student, uploads);
        }
        List<GeminiAssistantClient.Turn> history =
                previous.stream()
                        .filter(
                                m ->
                                        m.getSenderRole().equals("STUDENT")
                                                || (m.getSenderRole().equals("ASSISTANT")
                                                        && java.util.Set.of(
                                                                        "GEMINI",
                                                                        "GEMINI_ACADEMIC",
                                                                        "ACADEMIC")
                                                                .contains(
                                                                        m.getProvider() == null
                                                                                ? ""
                                                                                : m.getProvider())))
                        .map(
                                m ->
                                        new GeminiAssistantClient.Turn(
                                                m.getSenderRole().equals("STUDENT")
                                                        ? "user"
                                                        : "model",
                                                m.getSenderRole().equals("ASSISTANT")
                                                                && !"GEMINI".equals(m.getProvider())
                                                        ? "Mình đã trả kết quả học vụ riêng cho yêu"
                                                              + " cầu ngay trước. Nội dung riêng"
                                                              + " không được đưa vào ngữ cảnh này;"
                                                              + " nếu sinh viên chỉ hỏi có hiểu ý"
                                                              + " không thì hãy trao đổi về ý định,"
                                                              + " không tự tra cứu lại."
                                                        : m.getBody()))
                        .toList();
        var attachmentMap = attachmentService.summaries(List.of(student));
        var visibleAttachments = attachmentMap.getOrDefault(student.getMessageId(), List.of());
        return new Prepared(
                conversation.getConversationId(),
                conversation.getTitle(),
                student.getMessageId(),
                question,
                history,
                modelAttachments,
                visibleAttachments);
    }

    @Transactional
    public Message finish(Long conversationId, AssistantService.Answer answer, SessionUser user) {
        var conversation =
                conversations
                        .findById(conversationId)
                        .filter(c -> c.getStudent().getAccountId().equals(user.accountId()))
                        .orElseThrow(
                                () -> new IllegalArgumentException("Không tìm thấy hội thoại."));
        var message = new Message();
        message.setConversation(conversation);
        message.setSenderRole("ASSISTANT");
        message.setBody(answer.text());
        message.setProvider(answer.provider());
        message.setCreatedAt(LocalDateTime.now());
        message.setSourceArticleIds(
                answer.sources().stream()
                        .map(a -> a.getArticleId().toString())
                        .reduce((a, b) -> a + "," + b)
                        .orElse(null));
        message.setSourceLinks(ChatSourceLinks.encode(ChatSourceLinks.forAnswer(answer)));
        messages.save(message);
        conversation.setUpdatedAt(message.getCreatedAt());
        conversations.save(conversation);
        return message;
    }

    @Transactional(readOnly = true)
    public List<Message> history(Long id, SessionUser user) {
        conversations
                .findById(id)
                .filter(c -> c.getStudent().getAccountId().equals(user.accountId()))
                .filter(c -> !"ARCHIVED".equals(c.getStatus()))
                .filter(c -> c.getSupportCase() == null)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy hội thoại."));
        return messages.findByConversation_ConversationIdOrderByCreatedAtAsc(id);
    }

    public record Prepared(
            Long conversationId,
            String title,
            Long userMessageId,
            String question,
            List<GeminiAssistantClient.Turn> history,
            List<GeminiAssistantClient.Attachment> modelAttachments,
            List<MessageAttachmentService.AttachmentView> attachments) {}
}
