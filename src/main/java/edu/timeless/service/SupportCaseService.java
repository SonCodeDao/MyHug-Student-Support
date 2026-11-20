package edu.timeless.service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import edu.timeless.domain.Account;
import edu.timeless.domain.Campus;
import edu.timeless.domain.CampusService;
import edu.timeless.domain.Conversation;
import edu.timeless.domain.Message;
import edu.timeless.domain.Notification;
import edu.timeless.domain.SupportCase;
import edu.timeless.dto.SupportCaseForm;
import edu.timeless.repository.AccountRepository;
import edu.timeless.repository.CampusRepository;
import edu.timeless.repository.CampusServiceRepository;
import edu.timeless.repository.ConversationRepository;
import edu.timeless.repository.MessageRepository;
import edu.timeless.repository.NotificationRepository;
import edu.timeless.repository.SupportCaseRepository;
import edu.timeless.web.SessionUser;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class SupportCaseService {
    private static final Set<String> VALID_STATUSES = Set.of("OPEN", "IN_PROGRESS", "WAITING_STUDENT", "RESOLVED", "CLOSED");
    private final SupportCaseRepository cases;
    private final AccountRepository accounts;
    private final CampusRepository campuses;
    private final CampusServiceRepository services;
    private final ConversationRepository conversations;
    private final MessageRepository messages;
    private final NotificationRepository notifications;

    @Transactional
    public SupportCase create(SupportCaseForm form, SessionUser user, boolean fromAi) {
        Account student = accounts.findById(user.accountId())
                .orElseThrow(() -> new IllegalStateException("Không tìm thấy tài khoản demo."));
        Campus campus = campuses.findById(form.getCampusId())
                .filter(Campus::isActive).orElseThrow(() -> new IllegalArgumentException("Cơ sở hiện không hoạt động."));
        if (student.getCampus() != null && !student.getCampus().getCampusId().equals(campus.getCampusId())) {
            throw new IllegalArgumentException("Yêu cầu chỉ được gửi trong cơ sở của phiên sinh viên hiện tại.");
        }
        CampusService service = services.findById(form.getServiceId())
                .filter(CampusService::isActive)
                .filter(CampusService::isOnlineAvailable)
                .orElseThrow(() -> new IllegalArgumentException("Dịch vụ trực tuyến hiện không khả dụng."));

        Conversation conversation = null;
        if (form.getConversationId() != null) {
            conversation = conversations.findById(form.getConversationId())
                    .filter(item -> item.getStudent().getAccountId().equals(student.getAccountId()))
                    .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy hội thoại của bạn."));
            if (conversation.getSupportCase() != null) {
                throw new IllegalArgumentException("Hội thoại này đã được gắn với một yêu cầu hỗ trợ khác.");
            }
        }

        LocalDateTime now = LocalDateTime.now();
        SupportCase supportCase = new SupportCase();
        supportCase.setCaseNumber("TL-" + now.toLocalDate().toString().replace("-", "") + "-"
                + UUID.randomUUID().toString().substring(0, 6).toUpperCase());
        supportCase.setStudent(student);
        supportCase.setCampus(campus);
        supportCase.setService(service);
        supportCase.setChannel(fromAi ? "AI" : "WEB");
        supportCase.setSubject(form.getSubject().trim());
        supportCase.setSummary(form.getSummary().trim());
        supportCase.setStatus("OPEN");
        supportCase.setPriority("NORMAL");
        supportCase.setSlaDueAt(now.plusHours(8));
        supportCase.setCreatedAt(now);
        supportCase.setUpdatedAt(now);
        supportCase = cases.save(supportCase);

        if (conversation == null) {
            conversation = new Conversation();
            conversation.setStudent(student);
            conversation.setTitle(supportCase.getCaseNumber() + " · " + supportCase.getSubject());
            conversation.setCreatedAt(now);
        }
        conversation.setSupportCase(supportCase);
        conversation.setStatus("ESCALATED");
        conversation.setUpdatedAt(now);
        conversation = conversations.save(conversation);
        append(conversation, "SYSTEM", "Yêu cầu " + supportCase.getCaseNumber()
                + " đã được gửi tới nhân viên. Nội dung cần hỗ trợ: " + supportCase.getSummary(), now);

        notify(student, "Đã tiếp nhận yêu cầu " + supportCase.getCaseNumber(),
                "Yêu cầu " + service.getName() + " đã vào hàng xử lý. Mã yêu cầu: " + supportCase.getCaseNumber(), now);
        notifyFirstStaff(campus.getCampusId(), "Có yêu cầu hỗ trợ mới " + supportCase.getCaseNumber(),
                student.getFullName() + " vừa gửi yêu cầu " + supportCase.getSubject() + ".", now);
        return supportCase;
    }

    @Transactional(readOnly = true)
    public CaseThread threadForStudent(long caseId, SessionUser student) {
        SupportCase supportCase = cases.findByCaseIdAndStudent_AccountId(caseId, student.accountId())
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy yêu cầu của bạn."));
        List<Message> thread = conversations.findFirstBySupportCase_CaseIdOrderByUpdatedAtDesc(caseId)
                .map(item -> messages.findByConversation_ConversationIdOrderByCreatedAtAsc(item.getConversationId()))
                .orElse(List.of());
        return new CaseThread(supportCase, thread);
    }

    @Transactional(readOnly = true)
    public CaseThread threadForStaff(long caseId, SessionUser staff) {
        SupportCase supportCase = cases.findByCaseId(caseId)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy yêu cầu."));
        verifyStaffCampus(supportCase, staff);
        List<Message> thread = conversations.findFirstBySupportCase_CaseIdOrderByUpdatedAtDesc(caseId)
                .map(item -> messages.findByConversation_ConversationIdOrderByCreatedAtAsc(item.getConversationId()))
                .orElse(List.of());
        return new CaseThread(supportCase, thread);
    }

    @Transactional
    public SupportCase replyAsStudent(long caseId, String body, SessionUser student) {
        validateMessage(body);
        SupportCase supportCase = cases.findByCaseIdAndStudent_AccountId(caseId, student.accountId())
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy yêu cầu của bạn."));
        if (Set.of("RESOLVED", "CLOSED").contains(supportCase.getStatus())) {
            throw new IllegalArgumentException("Yêu cầu đã kết thúc. Tạo yêu cầu mới nếu bạn vẫn cần hỗ trợ.");
        }
        LocalDateTime now = LocalDateTime.now();
        Conversation conversation = conversationFor(supportCase, now);
        append(conversation, "STUDENT", body.trim(), now);
        if (supportCase.getStatus().equals("WAITING_STUDENT")) supportCase.setStatus("IN_PROGRESS");
        supportCase.setUpdatedAt(now);
        cases.save(supportCase);
        if (supportCase.getAssignee() != null) {
            notify(supportCase.getAssignee(), "Sinh viên đã phản hồi " + supportCase.getCaseNumber(),
                    "Mở yêu cầu để đọc nội dung phản hồi mới.", now);
        } else {
            notifyFirstStaff(supportCase.getCampus().getCampusId(), "Sinh viên đã phản hồi " + supportCase.getCaseNumber(),
                    "Mở yêu cầu để đọc nội dung phản hồi mới.", now);
        }
        return supportCase;
    }

    @Transactional
    public SupportCase replyAsStaff(long caseId, String body, SessionUser staff) {
        validateMessage(body);
        SupportCase supportCase = cases.findByCaseId(caseId)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy yêu cầu."));
        verifyStaffCampus(supportCase, staff);
        if (Set.of("RESOLVED", "CLOSED").contains(supportCase.getStatus())) {
            throw new IllegalArgumentException("Yêu cầu đã kết thúc. Hãy đổi trạng thái để tiếp tục xử lý.");
        }
        LocalDateTime now = LocalDateTime.now();
        Account assignedStaff = accounts.findById(staff.accountId())
                .orElseThrow(() -> new IllegalStateException("Không tìm thấy tài khoản nhân viên."));
        Conversation conversation = conversationFor(supportCase, now);
        append(conversation, "STAFF", body.trim(), now);
        supportCase.setAssignee(assignedStaff);
        supportCase.setStatus("WAITING_STUDENT");
        supportCase.setUpdatedAt(now);
        cases.save(supportCase);
        notify(supportCase.getStudent(), "Nhân viên đã phản hồi " + supportCase.getCaseNumber(),
                "Mở yêu cầu để đọc phản hồi và gửi thêm thông tin nếu cần.", now);
        return supportCase;
    }

    @Transactional
    public SupportCase updateStatus(long caseId, String status, SessionUser staff) {
        if (!VALID_STATUSES.contains(status)) throw new IllegalArgumentException("Trạng thái yêu cầu không hợp lệ.");
        SupportCase supportCase = cases.findByCaseId(caseId)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy yêu cầu."));
        verifyStaffCampus(supportCase, staff);
        if (!canTransition(supportCase.getStatus(), status)) {
            throw new IllegalArgumentException("Không thể chuyển từ " + supportCase.getStatus() + " sang " + status + ".");
        }
        if (supportCase.getStatus().equals(status)) return supportCase;

        LocalDateTime now = LocalDateTime.now();
        supportCase.setStatus(status);
        supportCase.setAssignee(accounts.getReferenceById(staff.accountId()));
        supportCase.setUpdatedAt(now);
        supportCase.setClosedAt((status.equals("RESOLVED") || status.equals("CLOSED")) ? now : null);
        supportCase = cases.save(supportCase);
        notify(supportCase.getStudent(), "Cập nhật yêu cầu " + supportCase.getCaseNumber(),
                "Trạng thái mới: " + statusLabel(status) + ".", now);
        return supportCase;
    }

    private Conversation conversationFor(SupportCase supportCase, LocalDateTime now) {
        return conversations.findFirstBySupportCase_CaseIdOrderByUpdatedAtDesc(supportCase.getCaseId())
                .orElseGet(() -> {
                    Conversation created = new Conversation();
                    created.setStudent(supportCase.getStudent());
                    created.setSupportCase(supportCase);
                    created.setTitle(supportCase.getCaseNumber() + " · " + supportCase.getSubject());
                    created.setStatus("ESCALATED");
                    created.setCreatedAt(now);
                    created.setUpdatedAt(now);
                    return conversations.save(created);
                });
    }

    private void append(Conversation conversation, String role, String body, LocalDateTime now) {
        Message message = new Message();
        message.setConversation(conversation);
        message.setSenderRole(role);
        message.setBody(body);
        message.setCreatedAt(now);
        messages.save(message);
        conversation.setUpdatedAt(now);
        conversations.save(conversation);
    }

    private void verifyStaffCampus(SupportCase supportCase, SessionUser user) {
        if (user.hasRole("ADMIN")) return;
        if (!(user.hasRole("STAFF") || user.hasRole("SUPERVISOR")) || user.campusId() == null
                || !user.campusId().equals(supportCase.getCampus().getCampusId())) {
            throw new IllegalArgumentException("Yêu cầu thuộc cơ sở khác hoặc vai trò không phù hợp.");
        }
    }

    private boolean canTransition(String current, String next) {
        if (current.equals(next)) return true;
        return switch (current) {
            case "OPEN" -> Set.of("IN_PROGRESS", "WAITING_STUDENT", "RESOLVED", "CLOSED").contains(next);
            case "IN_PROGRESS" -> Set.of("WAITING_STUDENT", "RESOLVED", "CLOSED").contains(next);
            case "WAITING_STUDENT" -> Set.of("IN_PROGRESS", "RESOLVED", "CLOSED").contains(next);
            case "RESOLVED" -> Set.of("IN_PROGRESS", "CLOSED").contains(next);
            default -> false;
        };
    }

    private void validateMessage(String body) {
        if (body == null || body.isBlank()) throw new IllegalArgumentException("Nhập nội dung phản hồi.");
        if (body.trim().length() > 1200) throw new IllegalArgumentException("Phản hồi tối đa 1.200 ký tự.");
    }

    private void notifyFirstStaff(String campusId, String title, String body, LocalDateTime now) {
        accounts.findFirstByCampus_CampusIdAndRoleAndActiveTrueOrderByCreatedAtAsc(campusId, "STAFF")
                .ifPresent(staff -> notify(staff, title, body, now));
    }

    private void notify(Account account, String title, String body, LocalDateTime now) {
        Notification notification = new Notification();
        notification.setAccount(account);
        notification.setTitle(title);
        notification.setBody(body);
        notification.setCreatedAt(now);
        notifications.save(notification);
    }

    private String statusLabel(String status) {
        return switch (status) {
            case "OPEN" -> "Mới tiếp nhận";
            case "IN_PROGRESS" -> "Đang xử lý";
            case "WAITING_STUDENT" -> "Chờ sinh viên bổ sung";
            case "RESOLVED" -> "Đã giải quyết";
            case "CLOSED" -> "Đã đóng";
            default -> status;
        };
    }

    public record CaseThread(SupportCase supportCase, List<Message> messages) { }
}
