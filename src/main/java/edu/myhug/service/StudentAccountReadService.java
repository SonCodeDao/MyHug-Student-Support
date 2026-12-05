package edu.myhug.service;

import edu.myhug.academic.service.AcademicReadService;
import edu.myhug.academic.service.SchoolQuestionPolicy;
import edu.myhug.academic.service.SchoolQuestionPolicy.Intent;
import edu.myhug.campus.service.SchoolInformationReadService.Reply;
import edu.myhug.campus.service.SchoolPublicationService;
import edu.myhug.domain.AppointmentSlot;
import edu.myhug.domain.StudentAppointment;
import edu.myhug.repository.AccountRepository;
import edu.myhug.repository.AppointmentSlotRepository;
import edu.myhug.repository.NotificationRepository;
import edu.myhug.repository.StudentApplicationRepository;
import edu.myhug.repository.StudentAppointmentRepository;
import edu.myhug.repository.SupportCaseRepository;
import edu.myhug.web.SessionUser;

import lombok.RequiredArgsConstructor;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class StudentAccountReadService {
    public static final Set<Intent> INTENTS =
            Set.of(
                    Intent.PROFILE,
                    Intent.APPOINTMENTS,
                    Intent.ENQUIRIES,
                    Intent.NOTIFICATIONS,
                    Intent.MY_EVENTS,
                    Intent.STUDENT_OVERVIEW);
    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("dd/MM/yyyy · HH:mm");
    private static final Map<String, String> CASE_STATES =
            Map.of(
                    "OPEN",
                    "Chờ tiếp nhận",
                    "IN_PROGRESS",
                    "Đang xử lý",
                    "WAITING_STUDENT",
                    "Chờ bạn phản hồi",
                    "RESOLVED",
                    "Đã giải quyết",
                    "CLOSED",
                    "Đã đóng",
                    "CANCELLED",
                    "Đã hủy");
    private final AccountRepository accounts;
    private final AcademicReadService academics;
    private final StudentAppointmentRepository appointments;
    private final AppointmentSlotRepository slots;
    private final StudentApplicationRepository applications;
    private final SupportCaseRepository cases;
    private final NotificationRepository notifications;
    private final SchoolPublicationService publications;

    public Reply answer(Intent intent, SessionUser user, String query) {
        if (user == null || !user.hasRole("STUDENT")) {
            return new Reply(
                    "Bạn cần đăng nhập tài khoản sinh viên để tra cứu dữ liệu của mình.",
                    List.of());
        }
        String text = SchoolQuestionPolicy.normalize(query);
        return switch (intent) {
            case PROFILE -> profile(user, text);
            case APPOINTMENTS -> appointments(user, text);
            case ENQUIRIES -> enquiries(user, text);
            case NOTIFICATIONS -> notifications(user, text);
            case MY_EVENTS -> events(user);
            case STUDENT_OVERVIEW -> overview(user);
            default -> throw new IllegalArgumentException("Không hỗ trợ loại tra cứu này.");
        };
    }

    private Reply profile(SessionUser user, String query) {
        var student = academics.profile(user);
        var account = accounts.findById(user.accountId()).orElseThrow();
        var line =
                new StringBuilder("**Hồ sơ sinh viên của bạn**\n\n- **")
                        .append(account.getFullName())
                        .append("** · MSSV **")
                        .append(student.getStudentCode())
                        .append("**")
                        .append("\n- Lớp **")
                        .append(student.getClassName())
                        .append("** · khóa ")
                        .append(student.getCohort());
        if (account.getCampus() != null)
            line.append("\n- Cơ sở: **").append(account.getCampus().getName()).append("**");
        if (query.matches(".*(?:email|mail|lien he|dien thoai|sdt|contact).*")) {
            line.append("\n- Email: ")
                    .append(Objects.toString(account.getEmail(), "Chưa cập nhật"));
            line.append("\n- Điện thoại: ")
                    .append(Objects.toString(account.getPhone(), "Chưa cập nhật"));
        }
        if (query.matches(".*(?:nam sinh|sinh nam|birth).*")) {
            line.append("\n- Năm sinh: ")
                    .append(Objects.toString(account.getBirthYear(), "Chưa cập nhật"));
        }
        return reply(line.toString(), "Thông tin cá nhân", "/student/profile");
    }

    private Reply appointments(SessionUser user, String query) {
        var bookings = appointments.findByStudentIdOrderByCreatedAtDesc(user.accountId());
        var ids = bookings.stream().map(StudentAppointment::getSlotId).collect(Collectors.toSet());
        var byId =
                slots.findAllById(ids).stream()
                        .collect(Collectors.toMap(AppointmentSlot::getSlotId, Function.identity()));
        boolean history =
                query.matches(".*(?:lich su|da huy|da qua|da xong|tat ca|past|history).*");
        LocalDateTime now = LocalDateTime.now();
        LocalDate date =
                query.contains("ngay mai")
                        ? now.toLocalDate().plusDays(1)
                        : query.contains("hom nay") ? now.toLocalDate() : null;
        var selected =
                bookings.stream()
                        .filter(item -> byId.containsKey(item.getSlotId()))
                        .filter(
                                item ->
                                        history
                                                || ("BOOKED".equals(item.getStatus())
                                                        && byId.get(item.getSlotId())
                                                                .getStartsAt()
                                                                .isAfter(now)))
                        .filter(
                                item ->
                                        !query.contains("da huy")
                                                || "CANCELLED".equals(item.getStatus()))
                        .filter(
                                item ->
                                        date == null
                                                || byId.get(item.getSlotId())
                                                        .getStartsAt()
                                                        .toLocalDate()
                                                        .equals(date))
                        .sorted(
                                Comparator.comparing(
                                        item -> byId.get(item.getSlotId()).getStartsAt()))
                        .toList();
        var text =
                new StringBuilder(history ? "**Lịch tư vấn của bạn**" : "**Lịch tư vấn sắp tới**");
        if (selected.isEmpty()) text.append("\n\nChưa có lịch tư vấn phù hợp.");
        for (var item : selected.stream().limit(5).toList()) {
            var slot = byId.get(item.getSlotId());
            text.append("\n- **")
                    .append(slot.getStartsAt().format(WHEN))
                    .append("** · ")
                    .append(item.getTopic())
                    .append(" · ")
                    .append(slot.getAdvisorName())
                    .append(" · ");
            text.append(
                    "ONLINE".equals(item.getMode())
                            ? "Trực tuyến"
                            : Objects.toString(slot.getLocation(), "Tại cơ sở"));
            if (history) text.append(" · ").append(appointmentStatus(item.getStatus()));
        }
        return reply(text.toString(), "Mở lịch tư vấn", "/student/appointments");
    }

    private Reply enquiries(SessionUser user, String query) {
        var reference = Pattern.compile("\\bmh-[a-z0-9-]{3,}\\b").matcher(query);
        var mine =
                reference.find()
                        ? cases
                                .findByCaseNumberIgnoreCaseAndStudent_AccountId(
                                        reference.group(), user.accountId())
                                .stream()
                                .toList()
                        : cases.findByStudent_AccountIdOrderByUpdatedAtDesc(
                                        user.accountId(), PageRequest.of(0, 5))
                                .getContent();
        var links = new ArrayList<ChatService.Source>();
        var text = new StringBuilder("**Yêu cầu hỗ trợ của bạn**");
        if (mine.isEmpty())
            text.append("\n\nChưa tìm thấy yêu cầu phù hợp trong tài khoản của bạn.");
        for (var item : mine.stream().limit(5).toList()) {
            text.append("\n- **")
                    .append(item.getSubject())
                    .append("** · ")
                    .append(item.getCaseNumber())
                    .append(" · ")
                    .append(CASE_STATES.getOrDefault(item.getStatus(), item.getStatus()));
            text.append(
                    item.getAssignee() == null
                            ? " · Chưa phân công"
                            : " · Phụ trách: " + item.getAssignee().getFullName());
            links.add(
                    new ChatService.Source(
                            "Xem yêu cầu " + item.getCaseNumber(),
                            "/student/cases/" + item.getCaseId()));
        }
        links.add(new ChatService.Source("Tất cả yêu cầu hỗ trợ", "/student/enquiries"));
        return new Reply(text.toString(), List.of(), links);
    }

    private Reply notifications(SessionUser user, String query) {
        var mine = notifications.findTop20ByAccount_AccountIdOrderByCreatedAtDesc(user.accountId());
        boolean unreadOnly = query.matches(".*(?:chua doc|unread).*");
        var selected =
                mine.stream()
                        .filter(note -> !unreadOnly || note.getReadAt() == null)
                        .limit(5)
                        .toList();
        var text =
                new StringBuilder(unreadOnly ? "**Thông báo chưa đọc**" : "**Thông báo gần đây**");
        if (selected.isEmpty()) text.append("\n\nChưa có thông báo phù hợp.");
        selected.forEach(
                note ->
                        text.append("\n- **")
                                .append(note.getTitle())
                                .append("**")
                                .append(note.getReadAt() == null ? " · Chưa đọc" : "")
                                .append(" · ")
                                .append(note.getCreatedAt().format(WHEN))
                                .append("\n  ")
                                .append(note.getBody()));
        return reply(text.toString(), "Mở thông báo", "/student/notifications");
    }

    private Reply events(SessionUser user) {
        var now = LocalDateTime.now();
        var registered =
                publications.myEvents(user).stream()
                        .filter(
                                item ->
                                        "PUBLISHED".equals(item.getStatus())
                                                && item.getEndsAt().isAfter(now))
                        .toList();
        var text = new StringBuilder("**Sự kiện sắp tới bạn đã đăng ký**");
        var links = new ArrayList<ChatService.Source>();
        if (registered.isEmpty()) text.append("\n\nBạn chưa đăng ký sự kiện sắp tới.");
        for (var item : registered.stream().limit(5).toList()) {
            text.append("\n- **")
                    .append(item.getTitle())
                    .append("** · ")
                    .append(item.getStartsAt().format(WHEN));
            links.add(
                    new ChatService.Source(item.getTitle(), "/university/read/" + item.getSlug()));
        }
        links.add(new ChatService.Source("Mở danh sách sự kiện", "/university/events"));
        return new Reply(text.toString(), List.of(), links);
    }

    private Reply overview(SessionUser user) {
        var data = academics.snapshot(user, "");
        var work = applications.findByStudentIdOrderByUpdatedAtDesc(user.accountId());
        long toComplete =
                work.stream()
                        .filter(item -> Set.of("DRAFT", "NEEDS_INFO").contains(item.getStatus()))
                        .count();
        long awaiting =
                work.stream()
                        .filter(
                                item ->
                                        Set.of("SUBMITTED", "REVIEWING", "APPROVAL_PENDING")
                                                .contains(item.getStatus()))
                        .count();
        var summary = data.summary();
        String gpa = summary.gpa4() == null ? "chưa có" : summary.gpa4() + "/4";
        String overview =
                "**Tổng quan của bạn**\n\n- Lớp **"
                        + data.student().getClassName()
                        + "** · "
                        + data.program().getName()
                        + "\n- GPA tích lũy **"
                        + gpa
                        + "** · "
                        + summary.earnedCredits()
                        + "/"
                        + data.program().getGraduationCredits()
                        + " tín chỉ đã đạt."
                        + "\n- Học phí còn phải đóng: **"
                        + AcademicReadService.money(data.balance())
                        + "**."
                        + "\n- Hồ sơ: "
                        + toComplete
                        + " bản nháp/cần bổ sung · "
                        + awaiting
                        + " đang chờ xử lý.";
        return reply(overview, "Mở tổng quan sinh viên", "/student");
    }

    private String appointmentStatus(String status) {
        return switch (status) {
            case "BOOKED" -> "Đã xác nhận";
            case "CANCELLED" -> "Đã hủy";
            case "COMPLETED" -> "Đã hoàn thành";
            case "NO_SHOW" -> "Không tham dự";
            default -> status;
        };
    }

    private Reply reply(String text, String title, String path) {
        return new Reply(text, List.of(), List.of(new ChatService.Source(title, path)));
    }
}
