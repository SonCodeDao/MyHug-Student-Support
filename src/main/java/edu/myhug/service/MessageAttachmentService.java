package edu.myhug.service;

import edu.myhug.domain.Message;
import edu.myhug.domain.MessageAttachment;
import edu.myhug.repository.MessageAttachmentRepository;
import edu.myhug.repository.SupportCaseRepository;
import edu.myhug.web.SessionUser;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.*;

@Service
@RequiredArgsConstructor
public class MessageAttachmentService {
    public static final int MAX_FILES = 5;
    public static final long MAX_FILE_BYTES = 4L * 1024 * 1024;
    public static final long MAX_TOTAL_BYTES = 6L * 1024 * 1024;
    private final MessageAttachmentRepository attachments;
    private final SupportCaseRepository cases;

    @Transactional
    public List<GeminiAssistantClient.Attachment> save(
            Message message, List<MultipartFile> uploads) {
        List<MultipartFile> selected =
                uploads == null
                        ? List.of()
                        : uploads.stream().filter(file -> file != null && !file.isEmpty()).toList();
        if (selected.isEmpty()) return List.of();
        if (selected.size() > MAX_FILES)
            throw new IllegalArgumentException("Có thể đính kèm tối đa 5 tệp trong một tin nhắn.");

        long total = 0;
        List<GeminiAssistantClient.Attachment> saved = new ArrayList<>();
        for (MultipartFile upload : selected) {
            if (upload.getSize() > MAX_FILE_BYTES)
                throw new IllegalArgumentException("Mỗi tệp đính kèm tối đa 4 MB.");
            total += upload.getSize();
            if (total > MAX_TOTAL_BYTES)
                throw new IllegalArgumentException(
                        "Tổng dung lượng tệp trong một tin nhắn tối đa 6 MB.");
            try {
                byte[] bytes = upload.getBytes();
                String filename = safeFilename(upload.getOriginalFilename());
                String type = verifyType(filename, bytes);
                MessageAttachment item = new MessageAttachment();
                item.setMessage(message);
                item.setFileName(filename);
                item.setContentType(type);
                item.setSizeBytes(bytes.length);
                item.setContent(bytes);
                item.setUploadedAt(LocalDateTime.now());
                attachments.save(item);
                saved.add(forAssistant(filename, type, bytes));
            } catch (IOException error) {
                throw new IllegalArgumentException(
                        "Không đọc được tệp đính kèm. Hãy chọn lại tệp.");
            }
        }
        return List.copyOf(saved);
    }

    @Transactional(readOnly = true)
    public Map<Long, List<AttachmentView>> summaries(Collection<Message> messages) {
        List<Long> ids =
                messages.stream().map(Message::getMessageId).filter(Objects::nonNull).toList();
        if (ids.isEmpty()) return Map.of();
        Map<Long, List<AttachmentView>> result = new LinkedHashMap<>();
        for (var row : attachments.findSummariesByMessageIds(ids)) {
            result.computeIfAbsent(row.getMessageId(), ignored -> new ArrayList<>())
                    .add(
                            new AttachmentView(
                                    row.getAttachmentId(),
                                    row.getFileName(),
                                    row.getContentType(),
                                    row.getSizeBytes()));
        }
        return result;
    }

    @Transactional(readOnly = true)
    public List<GeminiAssistantClient.Attachment> forMessage(Long messageId) {
        return attachments.findByMessage_MessageIdOrderByAttachmentIdAsc(messageId).stream()
                .map(
                        file ->
                                forAssistant(
                                        file.getFileName(),
                                        file.getContentType(),
                                        file.getContent()))
                .toList();
    }

    @Transactional(readOnly = true)
    public Download download(long attachmentId, SessionUser user) {
        MessageAttachment file =
                attachments
                        .findById(attachmentId)
                        .orElseThrow(
                                () -> new IllegalArgumentException("Không tìm thấy tệp đính kèm."));
        var conversation = file.getMessage().getConversation();
        if (user.hasRole("STUDENT")) {
            if (!conversation.getStudent().getAccountId().equals(user.accountId()))
                throw new IllegalArgumentException("Không tìm thấy tệp đính kèm.");
        } else {
            if (conversation.getSupportCase() == null)
                throw new IllegalArgumentException("Không tìm thấy tệp đính kèm.");
            var supportCase =
                    cases.findById(conversation.getSupportCase().getCaseId())
                            .orElseThrow(
                                    () ->
                                            new IllegalArgumentException(
                                                    "Không tìm thấy tệp đính kèm."));
            boolean sameCampus =
                    user.campusId() != null
                            && user.campusId().equals(supportCase.getCampus().getCampusId());
            boolean sameDepartment =
                    user.hasRole("DEPARTMENT_MANAGER")
                            && sameCampus
                            && user.department() != null
                            && supportCase.getService().getDepartment() != null
                            && user.department()
                                    .equalsIgnoreCase(supportCase.getService().getDepartment());
            boolean campusStaff =
                    (user.hasRole("STAFF") || user.hasRole("SUPERVISOR")) && sameCampus;
            if (!user.hasRole("ADMIN") && !sameDepartment && !campusStaff) {
                throw new IllegalArgumentException("Không tìm thấy tệp đính kèm.");
            }
        }
        return new Download(file.getFileName(), file.getContentType(), file.getContent());
    }

    private String safeFilename(String raw) {
        if (raw == null || raw.isBlank())
            throw new IllegalArgumentException("Tệp cần có tên hợp lệ.");
        String clean = raw.replace('\\', '/');
        clean =
                clean.substring(clean.lastIndexOf('/') + 1)
                        .replaceAll("[\\p{Cntrl}<>:\"|?*]", "_")
                        .trim();
        if (clean.isBlank()) throw new IllegalArgumentException("Tệp cần có tên hợp lệ.");
        return clean.length() > 180 ? clean.substring(clean.length() - 180) : clean;
    }

    private String verifyType(String filename, byte[] bytes) {
        if (bytes.length == 0) throw new IllegalArgumentException("Không thể đính kèm tệp rỗng.");
        String extension =
                filename.substring(filename.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
        if (extension.equals("pdf")
                && bytes.length >= 5
                && bytes[0] == '%'
                && bytes[1] == 'P'
                && bytes[2] == 'D'
                && bytes[3] == 'F'
                && bytes[4] == '-') return "application/pdf";
        if (extension.equals("png")
                && bytes.length >= 8
                && Arrays.equals(
                        Arrays.copyOf(bytes, 8),
                        new byte[] {(byte) 0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a}))
            return "image/png";
        if ((extension.equals("jpg") || extension.equals("jpeg"))
                && bytes.length >= 3
                && (bytes[0] & 0xff) == 0xff
                && (bytes[1] & 0xff) == 0xd8
                && (bytes[2] & 0xff) == 0xff) return "image/jpeg";
        if (extension.equals("txt")) {
            verifyUtf8Text(bytes);
            return "text/plain";
        }
        if (extension.equals("csv")) {
            verifyUtf8Text(bytes);
            return "text/csv";
        }
        if (Set.of("docx", "xlsx", "pptx").contains(extension)
                && OfficeTextExtractor.isOpenXml(filename, bytes)) {
            return switch (extension) {
                case "docx" ->
                        "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
                case "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
                default ->
                        "application/vnd.openxmlformats-officedocument.presentationml.presentation";
            };
        }
        throw new IllegalArgumentException(
                "Chỉ nhận tệp PDF, PNG, JPG, TXT, CSV, DOCX, XLSX hoặc PPTX hợp lệ.");
    }

    private void verifyUtf8Text(byte[] bytes) {
        try {
            StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes));
            for (byte value : bytes)
                if (value == 0)
                    throw new IllegalArgumentException("Tệp văn bản có nội dung không hợp lệ.");
        } catch (CharacterCodingException invalid) {
            throw new IllegalArgumentException("Tệp TXT/CSV phải dùng mã hóa UTF-8.");
        }
    }

    private GeminiAssistantClient.Attachment forAssistant(
            String filename, String contentType, byte[] content) {
        if ("text/csv".equals(contentType)
                || contentType.startsWith("application/vnd.openxmlformats-officedocument.")) {
            String text = OfficeTextExtractor.extract(filename, content);
            if (text.isBlank())
                text =
                        "Không trích xuất được văn bản trong tệp này. Nếu đây là tài liệu quét, hãy"
                                + " gửi bản PDF có thể tìm kiếm hoặc ảnh rõ nét.";
            return new GeminiAssistantClient.Attachment(
                    filename, "text/plain", text.getBytes(StandardCharsets.UTF_8));
        }
        return new GeminiAssistantClient.Attachment(filename, contentType, content);
    }

    public record AttachmentView(
            Long attachmentId, String fileName, String contentType, Long sizeBytes) {}

    public record Download(String fileName, String contentType, byte[] content) {}
}
