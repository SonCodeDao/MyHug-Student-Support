package edu.myhug.service;

import edu.myhug.domain.*;
import edu.myhug.repository.*;
import edu.myhug.web.PortalText;
import edu.myhug.web.SessionUser;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class AppointmentService {
    private final AppointmentSlotRepository slots;
    private final StudentAppointmentRepository appointments;
    private final AccountRepository accounts;
    private final NotificationRepository notifications;
    private final PortalText text;
    private final StudentEmailNotificationService studentEmails;

    @Transactional
    public void book(
            Long slotId, String topic, String note, String mode, Long changeId, SessionUser user) {
        require(
                user.hasRole("STUDENT"),
                "Chỉ sinh viên được đặt lịch.",
                "Only students can book an appointment.");
        accounts.lockByAccountId(user.accountId())
                .orElseThrow(() -> new IllegalArgumentException("Tài khoản không tồn tại."));
        var slot =
                slots.lockById(slotId)
                        .orElseThrow(
                                () ->
                                        new IllegalArgumentException(
                                                text.t(
                                                        "Khung giờ không tồn tại.",
                                                        "Time slot not found.")));
        require(
                slot.isActive()
                        && slot.getCampusId().equals(user.campusId())
                        && slot.getStartsAt().isAfter(LocalDateTime.now()),
                "Khung giờ đã đóng hoặc thuộc cơ sở khác.",
                "This time slot is unavailable or belongs to another campus.");
        require(
                !appointments.existsBySlotIdAndStatus(slotId, "BOOKED"),
                "Khung giờ vừa có người đặt. Chọn giờ khác.",
                "This time slot was just booked. Choose another one.");
        topic = topic == null ? "" : topic.trim();
        note = note == null ? "" : note.trim();
        require(
                topic.length() >= 5 && topic.length() <= 180 && note.length() <= 1200,
                "Chủ đề cần 5–180 ký tự, ghi chú tối đa 1.200 ký tự.",
                "Topic must be 5–180 characters; notes up to 1,200 characters.");
        require(
                Set.of("CAMPUS", "ONLINE").contains(mode),
                "Hình thức không hợp lệ.",
                "Invalid appointment mode.");
        for (var existing : appointments.findByStudentIdOrderByCreatedAtDesc(user.accountId())) {
            if (!existing.getStatus().equals("BOOKED")
                    || existing.getAppointmentId().equals(changeId)) continue;
            var other = slots.findById(existing.getSlotId()).orElseThrow();
            require(
                    !slot.getStartsAt().isBefore(other.getEndsAt())
                            || !other.getStartsAt().isBefore(slot.getEndsAt()),
                    "Bạn đã có lịch hẹn trùng giờ.",
                    "You already have an appointment at this time.");
        }
        AppointmentSlot previousSlot = null;
        if (changeId != null) {
            var old = owned(changeId, user);
            require(
                    old.getStatus().equals("BOOKED")
                            && slots.findById(old.getSlotId())
                                    .orElseThrow()
                                    .getStartsAt()
                                    .isAfter(LocalDateTime.now()),
                    "Lịch cũ đã bắt đầu hoặc kết thúc.",
                    "The previous appointment has started or ended.");
            previousSlot = slots.findById(old.getSlotId()).orElseThrow();
            old.setStatus("CANCELLED");
            appointments.saveAndFlush(old);
        }
        var item = new StudentAppointment();
        item.setStudentId(user.accountId());
        item.setSlotId(slotId);
        item.setTopic(topic);
        item.setNote(note);
        item.setMode(mode);
        item.setStatus("BOOKED");
        item.setCreatedAt(LocalDateTime.now());
        appointments.save(item);
        notify(
                user.accountId(),
                text.t("Lịch tư vấn đã được xác nhận", "Appointment confirmed"),
                slot.getAdvisorName() + " · " + slot.getStartsAt().toString().replace('T', ' '),
                "/student/appointments");
        notify(
                slot.getStaffId(),
                text.t("Có lịch tư vấn mới", "New appointment"),
                user.fullName() + " · " + topic,
                "/staff/workspace?view=appointments");
        if (previousSlot != null)
            notify(
                    previousSlot.getStaffId(),
                    text.t("Sinh viên đã đổi lịch tư vấn", "Student rescheduled an appointment"),
                    user.fullName()
                            + " · "
                            + previousSlot.getStartsAt().toString().replace('T', ' '),
                    "/staff/workspace?view=appointments");
    }

    @Transactional
    public void cancel(Long id, SessionUser user) {
        var item = owned(id, user);
        var slot = slots.findById(item.getSlotId()).orElseThrow();
        require(
                item.getStatus().equals("BOOKED")
                        && slot.getStartsAt().isAfter(LocalDateTime.now()),
                "Lịch đã bắt đầu hoặc kết thúc, không thể hủy.",
                "This appointment has started or ended and cannot be cancelled.");
        item.setStatus("CANCELLED");
        appointments.save(item);
        notify(
                user.accountId(),
                text.t("Đã hủy lịch tư vấn", "Appointment cancelled"),
                item.getTopic(),
                "/student/appointments");
        notify(
                slot.getStaffId(),
                text.t("Sinh viên đã hủy lịch tư vấn", "Student cancelled an appointment"),
                user.fullName() + " · " + slot.getStartsAt().toString().replace('T', ' '),
                "/staff/workspace?view=appointments");
    }

    @Transactional
    public void outcome(Long id, String status, String outcome, SessionUser user) {
        var item =
                appointments
                        .findById(id)
                        .orElseThrow(
                                () -> new IllegalArgumentException("Không tìm thấy lịch hẹn."));
        var slot = slots.findById(item.getSlotId()).orElseThrow();
        require(
                !user.hasRole("STUDENT")
                        && (user.hasRole("ADMIN") || slot.getCampusId().equals(user.campusId())),
                "Không có quyền cập nhật lịch này.",
                "You cannot update this appointment.");
        require(
                item.getStatus().equals("BOOKED")
                        && Set.of("COMPLETED", "NO_SHOW").contains(status),
                "Trạng thái lịch không hợp lệ.",
                "Invalid appointment status.");
        require(
                !slot.getStartsAt().isAfter(LocalDateTime.now()),
                "Chưa đến giờ hẹn, chưa thể ghi nhận kết quả.",
                "The appointment has not started yet.");
        outcome = outcome == null ? "" : outcome.trim();
        require(
                outcome.length() >= 10 && outcome.length() <= 1200,
                "Ghi nhận kết quả từ 10 đến 1.200 ký tự.",
                "Enter an outcome of 10–1,200 characters.");
        item.setStatus(status);
        item.setOutcome(outcome);
        appointments.save(item);
        notify(
                item.getStudentId(),
                text.t("Cập nhật kết quả tư vấn", "Appointment outcome updated"),
                outcome,
                "/student/appointments");
    }

    @Transactional
    public void createSlot(
            Long staffId,
            String campusId,
            String topic,
            String location,
            LocalDateTime start,
            LocalDateTime end) {
        accounts.lockByAccountId(staffId)
                .orElseThrow(() -> new IllegalArgumentException("Nhân viên không tồn tại."));
        var staff =
                accounts.findById(staffId)
                        .filter(
                                a ->
                                        a.isActive()
                                                && List.of("STAFF", "SUPERVISOR")
                                                        .contains(a.getRole()))
                        .orElseThrow(
                                () ->
                                        new IllegalArgumentException(
                                                "Nhân viên tư vấn không hợp lệ."));
        require(
                staff.getCampus() != null && staff.getCampus().getCampusId().equals(campusId),
                "Nhân viên không thuộc cơ sở này.",
                "The advisor is not assigned to this campus.");
        require(
                start.isAfter(LocalDateTime.now())
                        && end.isAfter(start)
                        && !end.isAfter(start.plusHours(2)),
                "Khung giờ phải ở tương lai và dài tối đa 2 giờ.",
                "Time slots must be in the future and no longer than two hours.");
        require(
                topic != null
                        && !topic.isBlank()
                        && topic.length() <= 120
                        && location != null
                        && !location.isBlank()
                        && location.length() <= 180,
                "Nhập chủ đề và địa điểm hợp lệ.",
                "Enter a valid topic and location.");
        boolean overlap =
                slots
                        .findByCampusIdAndActiveTrueAndStartsAtAfterOrderByStartsAtAsc(
                                campusId, LocalDateTime.now().minusHours(2))
                        .stream()
                        .anyMatch(
                                s ->
                                        s.getStaffId().equals(staffId)
                                                && start.isBefore(s.getEndsAt())
                                                && s.getStartsAt().isBefore(end));
        require(
                !overlap,
                "Chuyên viên đã có khung giờ trùng.",
                "The advisor already has an overlapping time slot.");
        var slot = new AppointmentSlot();
        slot.setStaffId(staffId);
        slot.setCampusId(campusId);
        slot.setAdvisorName(staff.getFullName());
        slot.setTopic(topic.trim());
        slot.setLocation(location.trim());
        slot.setStartsAt(start);
        slot.setEndsAt(end);
        slot.setActive(true);
        slots.save(slot);
    }

    @Transactional
    public void closeSlot(Long id) {
        var slot =
                slots.lockById(id)
                        .orElseThrow(
                                () -> new IllegalArgumentException("Khung giờ không tồn tại."));
        require(
                !appointments.existsBySlotIdAndStatus(id, "BOOKED"),
                "Khung giờ có lịch hẹn; cần xử lý lịch hẹn trước.",
                "This time slot has an active booking.");
        slot.setActive(false);
        slots.save(slot);
    }

    private StudentAppointment owned(Long id, SessionUser user) {
        return appointments
                .findById(id)
                .filter(a -> a.getStudentId().equals(user.accountId()))
                .orElseThrow(
                        () ->
                                new IllegalArgumentException(
                                        text.t(
                                                "Không tìm thấy lịch hẹn của bạn.",
                                                "Appointment not found.")));
    }

    private void notify(Long accountId, String title, String body, String actionUrl) {
        var n = new Notification();
        n.setAccount(accounts.getReferenceById(accountId));
        n.setTitle(title);
        n.setBody(body.length() > 600 ? body.substring(0, 600) : body);
        n.setActionUrl(actionUrl);
        n.setCreatedAt(LocalDateTime.now());
        notifications.save(n);
        studentEmails.queueStudentUpdate(accountId, title, body, actionUrl);
    }

    private void require(boolean condition, String vi, String en) {
        if (!condition) throw new IllegalArgumentException(text.t(vi, en));
    }
}
