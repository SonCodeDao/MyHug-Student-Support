package edu.myhug.service;

import edu.myhug.domain.Notification;
import edu.myhug.domain.StudentRestriction;
import edu.myhug.repository.AccountRepository;
import edu.myhug.repository.NotificationRepository;
import edu.myhug.repository.StudentRestrictionRepository;
import edu.myhug.repository.SupportCaseRepository;
import edu.myhug.web.SessionUser;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.Normalizer;
import java.time.LocalDateTime;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class StudentRestrictionService {
    private static final Set<String> MANAGERS = Set.of("ADMIN", "SUPERVISOR", "DEPARTMENT_MANAGER");
    private static final Set<Integer> DURATIONS = Set.of(1, 3, 7, 30);
    private final StudentRestrictionRepository restrictions;
    private final SupportCaseRepository cases;
    private final AccountRepository accounts;
    private final NotificationRepository notifications;

    @Transactional(readOnly = true)
    public StudentRestriction activeForStudent(long studentId) {
        return restrictions
                .findFirstByStudent_AccountIdAndRevokedAtIsNullAndExpiresAtAfterOrderByCreatedAtDesc(
                        studentId, LocalDateTime.now())
                .orElse(null);
    }

    @Transactional(readOnly = true)
    public boolean canOpenNewCase(long studentId) {
        return activeForStudent(studentId) == null;
    }

    public boolean canManageCase(edu.myhug.domain.SupportCase supportCase, SessionUser actor) {
        if (supportCase == null
                || actor == null
                || actor.role() == null
                || !MANAGERS.contains(actor.role().toUpperCase(java.util.Locale.ROOT)))
            return false;
        if (actor.hasRole("ADMIN")) return true;
        if (actor.campusId() == null
                || supportCase.getCampus() == null
                || !supportCase.getCampus().getCampusId().equals(actor.campusId())) return false;
        return !actor.hasRole("DEPARTMENT_MANAGER")
                || normalize(actor.department())
                        .equals(normalize(supportCase.getService().getDepartment()));
    }

    @Transactional(readOnly = true)
    public void requireCanOpenNewCase(long studentId) {
        StudentRestriction active = activeForStudent(studentId);
        if (active != null) {
            throw new IllegalArgumentException(
                    "Tài khoản đang tạm ngừng tạo yêu cầu mới đến "
                            + active.getExpiresAt()
                                    .format(
                                            java.time.format.DateTimeFormatter.ofPattern(
                                                    "dd/MM/yyyy HH:mm"))
                            + ". Bạn vẫn có thể theo dõi và trả lời các yêu cầu đang mở.");
        }
    }

    @Transactional
    public StudentRestriction restrictForCase(
            long caseId, int durationDays, String reason, SessionUser actor) {
        requireManager(actor);
        if (!DURATIONS.contains(durationDays))
            throw new IllegalArgumentException("Chọn thời hạn 1, 3, 7 hoặc 30 ngày.");
        String note = reason == null ? "" : reason.trim();
        if (note.length() < 12 || note.length() > 500) {
            throw new IllegalArgumentException("Lý do cần từ 12 đến 500 ký tự để lưu nhật ký.");
        }
        var supportCase =
                cases.findByCaseId(caseId)
                        .orElseThrow(
                                () ->
                                        new IllegalArgumentException(
                                                "Không tìm thấy yêu cầu hỗ trợ."));
        requireScope(supportCase, actor);
        var student = supportCase.getStudent();
        if (!"STUDENT".equalsIgnoreCase(student.getRole()))
            throw new IllegalArgumentException("Chỉ áp dụng hạn chế cho tài khoản sinh viên.");
        LocalDateTime now = LocalDateTime.now();
        if (restrictions
                .findFirstByStudent_AccountIdAndRevokedAtIsNullAndExpiresAtAfterOrderByCreatedAtDesc(
                        student.getAccountId(), now)
                .isPresent()) {
            throw new IllegalArgumentException("Sinh viên đã có hạn chế còn hiệu lực.");
        }
        StudentRestriction item = new StudentRestriction();
        item.setStudent(student);
        item.setCreatedBy(
                accounts.findById(actor.accountId())
                        .orElseThrow(
                                () ->
                                        new IllegalStateException(
                                                "Không tìm thấy tài khoản quản lý.")));
        item.setReason(note);
        item.setCreatedAt(now);
        item.setExpiresAt(now.plusDays(durationDays));
        item = restrictions.save(item);

        Notification notification = new Notification();
        notification.setAccount(student);
        notification.setTitle("Tạm hạn chế tạo yêu cầu hỗ trợ");
        notification.setBody(
                "Bạn vẫn có thể đăng nhập, xem và trả lời yêu cầu đang mở. Hạn chế tạo yêu cầu mới"
                        + " đến "
                        + item.getExpiresAt()
                                .format(
                                        java.time.format.DateTimeFormatter.ofPattern(
                                                "dd/MM/yyyy HH:mm"))
                        + ". Lý do: "
                        + note);
        notification.setCreatedAt(now);
        notification.setActionUrl("/student/enquiries");
        notifications.save(notification);
        return item;
    }

    @Transactional
    public void revokeForCase(long caseId, long restrictionId, SessionUser actor) {
        requireManager(actor);
        var supportCase =
                cases.findByCaseId(caseId)
                        .orElseThrow(
                                () ->
                                        new IllegalArgumentException(
                                                "Không tìm thấy yêu cầu hỗ trợ."));
        requireScope(supportCase, actor);
        StudentRestriction item =
                restrictions
                        .findByRestrictionId(restrictionId)
                        .orElseThrow(
                                () ->
                                        new IllegalArgumentException(
                                                "Không tìm thấy quyết định hạn chế."));
        if (!item.getStudent().getAccountId().equals(supportCase.getStudent().getAccountId())) {
            throw new IllegalArgumentException("Quyết định không thuộc sinh viên của hồ sơ này.");
        }
        if (item.getRevokedAt() != null || !item.getExpiresAt().isAfter(LocalDateTime.now())) {
            throw new IllegalArgumentException("Hạn chế này đã kết thúc.");
        }
        item.setRevokedAt(LocalDateTime.now());
        item.setRevokedBy(
                accounts.findById(actor.accountId())
                        .orElseThrow(
                                () ->
                                        new IllegalStateException(
                                                "Không tìm thấy tài khoản quản lý.")));
        restrictions.save(item);
        Notification notification = new Notification();
        notification.setAccount(item.getStudent());
        notification.setTitle("Đã gỡ hạn chế tạo yêu cầu");
        notification.setBody("Bạn có thể gửi yêu cầu hỗ trợ mới trở lại.");
        notification.setCreatedAt(LocalDateTime.now());
        notification.setActionUrl("/student/cases/new");
        notifications.save(notification);
    }

    private void requireManager(SessionUser actor) {
        if (actor == null
                || actor.accountId() == null
                || actor.role() == null
                || !MANAGERS.contains(actor.role().toUpperCase(java.util.Locale.ROOT))) {
            throw new IllegalArgumentException(
                    "Chỉ quản trị viên, giám sát hoặc quản lý phòng ban được phép hạn chế tài khoản"
                            + " sinh viên.");
        }
    }

    private void requireCampus(String caseCampus, SessionUser actor) {
        if (!actor.hasRole("ADMIN")
                && (actor.campusId() == null || !caseCampus.equals(actor.campusId()))) {
            throw new IllegalArgumentException("Chỉ quản lý tại cùng cơ sở được phép thao tác.");
        }
    }

    private void requireScope(edu.myhug.domain.SupportCase supportCase, SessionUser actor) {
        requireCampus(supportCase.getCampus().getCampusId(), actor);
        if (actor.hasRole("DEPARTMENT_MANAGER")
                && !normalize(actor.department())
                        .equals(normalize(supportCase.getService().getDepartment()))) {
            throw new IllegalArgumentException(
                    "Quản lý chỉ được áp dụng hạn chế cho yêu cầu thuộc phòng ban của mình.");
        }
    }

    private String normalize(String value) {
        return Normalizer.normalize(value == null ? "" : value, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .toLowerCase(java.util.Locale.ROOT)
                .trim();
    }
}
