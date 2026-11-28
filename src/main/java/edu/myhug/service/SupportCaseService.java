package edu.myhug.service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.web.multipart.MultipartFile;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import edu.myhug.domain.Account;
import edu.myhug.domain.Campus;
import edu.myhug.domain.CampusService;
import edu.myhug.domain.Conversation;
import edu.myhug.domain.Message;
import edu.myhug.domain.Notification;
import edu.myhug.domain.SupportCase;
import edu.myhug.dto.SupportCaseForm;
import edu.myhug.repository.AccountRepository;
import edu.myhug.repository.CampusRepository;
import edu.myhug.repository.CampusServiceRepository;
import edu.myhug.repository.ConversationRepository;
import edu.myhug.repository.MessageRepository;
import edu.myhug.repository.NotificationRepository;
import edu.myhug.repository.SupportCaseRepository;
import edu.myhug.web.SessionUser;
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
    private final MessageAttachmentService messageAttachments;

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
        supportCase.setCaseNumber("MH-" + now.toLocalDate().toString().replace("-", "") + "-"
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

    @Transactional(readOnly = true)
    public List<Account> assignableStaff(long caseId, SessionUser supervisor) {
        SupportCase supportCase = cases.findByCaseId(caseId)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy yêu cầu."));
        verifyStaffCampus(supportCase, supervisor);
        boolean manager = supervisor.hasRole("SUPERVISOR") || supervisor.hasRole("ADMIN");
        boolean assignedStaff = supervisor.hasRole("STAFF") && supportCase.getAssignee() != null
                && supportCase.getAssignee().getAccountId().equals(supervisor.accountId());
        if (!manager && !assignedStaff) {
            throw new IllegalArgumentException("Giám sát hoặc nhân viên đang phụ trách mới được phân công/chuyển giao yêu cầu.");
        }
        return accounts.findByCampus_CampusIdAndRoleInAndActiveTrueOrderByFullNameAsc(
                supportCase.getCampus().getCampusId(), List.of("STAFF", "SUPERVISOR"));
    }

    @Transactional
    public SupportCase assign(long caseId, Long targetAccountId, String reason, SessionUser supervisor) {
        SupportCase supportCase = cases.findByCaseId(caseId)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy yêu cầu."));
        verifyStaffCampus(supportCase, supervisor);
        boolean manager = supervisor.hasRole("SUPERVISOR") || supervisor.hasRole("ADMIN");
        Account currentOwner = supportCase.getAssignee();
        boolean assignedStaff = supervisor.hasRole("STAFF") && currentOwner != null
                && currentOwner.getAccountId().equals(supervisor.accountId());
        if (!manager && !assignedStaff) {
            throw new IllegalArgumentException("Giám sát hoặc nhân viên đang phụ trách mới được phân công/chuyển giao yêu cầu.");
        }
        if (Set.of("RESOLVED", "CLOSED").contains(supportCase.getStatus())) {
            throw new IllegalArgumentException("Yêu cầu đã kết thúc và không thể phân công.");
        }
        if (targetAccountId == null) throw new IllegalArgumentException("Chọn nhân viên nhận yêu cầu.");
        String handoff = reason == null ? "" : reason.trim();
        if (handoff.length() < 8 || handoff.length() > 300) throw new IllegalArgumentException("Ghi lý do chuyển giao từ 8 đến 300 ký tự.");
        Account target = accounts.findById(targetAccountId).filter(Account::isActive)
                .orElseThrow(() -> new IllegalArgumentException("Nhân viên nhận không còn hoạt động."));
        if (!Set.of("STAFF", "SUPERVISOR").contains(target.getRole()) || target.getCampus() == null
                || !supportCase.getCampus().getCampusId().equals(target.getCampus().getCampusId())) {
            throw new IllegalArgumentException("Chỉ được giao cho nhân viên hoặc giám sát đang hoạt động tại cùng cơ sở.");
        }
        Account previous = supportCase.getAssignee();
        if (previous != null && previous.getAccountId().equals(targetAccountId)) {
            throw new IllegalArgumentException("Yêu cầu đã được giao cho nhân viên này.");
        }
        if (!manager && previous == null) throw new IllegalArgumentException("Nhân viên chỉ có thể chuyển giao yêu cầu mình đang phụ trách.");
        LocalDateTime now = LocalDateTime.now();
        supportCase.setAssignee(target);
        supportCase.setUpdatedAt(now);
        supportCase = cases.save(supportCase);
        String action = previous == null ? "phân công" : "chuyển giao";
        String actorName = supervisor.fullName() == null ? "Giám sát" : supervisor.fullName();
        Conversation conversation = conversationFor(supportCase, now);
        String previousName = previous == null ? "chưa có người phụ trách" : previous.getFullName();
        append(conversation, "SYSTEM", actorName + " đã " + action + " yêu cầu từ " + previousName + " cho "
                + target.getFullName() + ". Lý do: " + handoff, now);
        notify(target, "Bạn được giao yêu cầu " + supportCase.getCaseNumber(),
                "Mở yêu cầu để tiếp nhận và tiếp tục hỗ trợ sinh viên.", now);
        if (previous != null) notify(previous, "Đã chuyển yêu cầu " + supportCase.getCaseNumber(),
                "Giám sát đã bàn giao yêu cầu cho " + target.getFullName() + ".", now);
        notify(supportCase.getStudent(), "Đã cập nhật người phụ trách " + supportCase.getCaseNumber(),
                "Nhân viên phụ trách yêu cầu của bạn: " + target.getFullName() + ".", now);
        return supportCase;
    }

    @Transactional
    public SupportCase replyAsStudent(long caseId, String body, SessionUser student) {
        return replyAsStudent(caseId, body, List.of(), student);
    }

    @Transactional
    public SupportCase replyAsStudent(long caseId, String body, List<MultipartFile> uploads, SessionUser student) {
        validateMessage(body, uploads);
        SupportCase supportCase = cases.findByCaseIdAndStudent_AccountId(caseId, student.accountId())
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy yêu cầu của bạn."));
        if (Set.of("RESOLVED", "CLOSED").contains(supportCase.getStatus())) {
            throw new IllegalArgumentException("Yêu cầu đã kết thúc. Tạo yêu cầu mới nếu bạn vẫn cần hỗ trợ.");
        }
        LocalDateTime now = LocalDateTime.now();
        Conversation conversation = conversationFor(supportCase, now);
        Message latest = append(conversation, "STUDENT", messageBody(body, uploads), now);
        messageAttachments.save(latest, uploads);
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
        return replyAsStaff(caseId, body, List.of(), staff);
    }

    @Transactional
    public SupportCase replyAsStaff(long caseId, String body, List<MultipartFile> uploads, SessionUser staff) {
        validateMessage(body, uploads);
        SupportCase supportCase = cases.findByCaseId(caseId)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy yêu cầu."));
        verifyStaffCampus(supportCase, staff);
        if (Set.of("RESOLVED", "CLOSED").contains(supportCase.getStatus())) {
            throw new IllegalArgumentException("Yêu cầu đã kết thúc. Hãy đổi trạng thái để tiếp tục xử lý.");
        }
        LocalDateTime now = LocalDateTime.now();
        Account assignedStaff = accounts.findById(staff.accountId())
                .orElseThrow(() -> new IllegalStateException("Không tìm thấy tài khoản nhân viên."));
        if (supportCase.getAssignee() != null && !supportCase.getAssignee().getAccountId().equals(staff.accountId())) {
            throw new IllegalArgumentException("Yêu cầu đang được giao cho nhân viên khác. Hãy nhờ giám sát chuyển giao trước.");
        }
        Conversation conversation = conversationFor(supportCase, now);
        if (supportCase.getAssignee() == null) {
            append(conversation, "SYSTEM", assignedStaff.getFullName() + " đã tiếp nhận và phụ trách yêu cầu.", now.minusSeconds(1));
        }
        Message latest = append(conversation, "STAFF", messageBody(body, uploads), now);
        messageAttachments.save(latest, uploads);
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
        boolean supervisor = staff.hasRole("SUPERVISOR") || staff.hasRole("ADMIN");
        if (status.equals("CLOSED") && !supervisor) {
            throw new IllegalArgumentException("Chỉ giám sát hoặc quản trị viên được đóng hẳn yêu cầu đã giải quyết.");
        }
        if (status.equals("IN_PROGRESS") && supportCase.getStatus().equals("OPEN")) {
            if (supportCase.getAssignee() != null && !supportCase.getAssignee().getAccountId().equals(staff.accountId())) {
                throw new IllegalArgumentException("Yêu cầu đã được giao cho nhân viên khác. Hãy nhờ giám sát chuyển giao.");
            }
            if (supportCase.getAssignee() == null) {
                supportCase.setAssignee(accounts.findById(staff.accountId())
                        .orElseThrow(() -> new IllegalStateException("Không tìm thấy tài khoản nhân viên.")));
                Conversation conversation = conversationFor(supportCase, now);
                append(conversation, "SYSTEM", staff.fullName() + " đã tiếp nhận và phụ trách yêu cầu.", now);
            }
        } else if (!(status.equals("CLOSED") && supervisor)
                && !(status.equals("IN_PROGRESS") && supportCase.getStatus().equals("RESOLVED") && supervisor)) {
            if (supportCase.getAssignee() == null || !supportCase.getAssignee().getAccountId().equals(staff.accountId())) {
                throw new IllegalArgumentException("Chỉ nhân viên đang phụ trách được cập nhật trạng thái. Giám sát cần ghi nhận chuyển giao trước.");
            }
        }
        if (status.equals("RESOLVED") || status.equals("WAITING_STUDENT")) {
            Conversation conversation = conversationFor(supportCase, now);
            Message latest = messages.findByConversation_ConversationIdOrderByCreatedAtAsc(conversation.getConversationId()).stream().reduce((first, second) -> second).orElse(null);
            if (latest == null || !"STAFF".equals(latest.getSenderRole())) {
                throw new IllegalArgumentException("Gửi phản hồi hoặc kết quả cho sinh viên trước khi chuyển trạng thái.");
            }
        }
        if (supportCase.getStatus().equals("RESOLVED") && status.equals("IN_PROGRESS") && !supervisor) {
            throw new IllegalArgumentException("Chỉ giám sát được mở lại yêu cầu đã giải quyết.");
        }
        supportCase.setStatus(status);
        supportCase.setUpdatedAt(now);
        supportCase.setClosedAt((status.equals("RESOLVED") || status.equals("CLOSED")) ? now : null);
        supportCase = cases.save(supportCase);
        Conversation conversation = conversationFor(supportCase, now);
        append(conversation, "SYSTEM", (staff.fullName() == null ? "Nhân viên" : staff.fullName())
                + " cập nhật trạng thái: " + statusLabel(status) + ".", now);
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

    private Message append(Conversation conversation, String role, String body, LocalDateTime now) {
        Message message = new Message();
        message.setConversation(conversation);
        message.setSenderRole(role);
        message.setBody(body);
        message.setCreatedAt(now);
        messages.save(message);
        conversation.setUpdatedAt(now);
        conversations.save(conversation);
        return message;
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

    private void validateMessage(String body, List<MultipartFile> uploads) {
        boolean hasFiles = uploads != null && uploads.stream().anyMatch(file -> file != null && !file.isEmpty());
        if ((body == null || body.isBlank()) && !hasFiles) throw new IllegalArgumentException("Nhập nội dung hoặc đính kèm ít nhất một tệp.");
        if (body != null && body.trim().length() > 1200) throw new IllegalArgumentException("Phản hồi tối đa 1.200 ký tự.");
    }

    private String messageBody(String body, List<MultipartFile> uploads) {
        if (body != null && !body.isBlank()) return body.trim();
        return "Đã gửi tệp đính kèm.";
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
            case "RESOLVED" -> "Đã giải quyết · chờ phản hồi";
            case "CLOSED" -> "Đã đóng";
            default -> status;
        };
    }

    public record CaseThread(SupportCase supportCase, List<Message> messages) { }
}
