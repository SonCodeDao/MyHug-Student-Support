package edu.myhug.service;

import edu.myhug.domain.WorkShift;
import edu.myhug.repository.AccountRepository;
import edu.myhug.repository.CampusRepository;
import edu.myhug.repository.CounterRepository;
import edu.myhug.repository.WorkShiftRepository;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ShiftService {
    private final AccountRepository accounts;
    private final CampusRepository campuses;
    private final CounterRepository counters;
    private final WorkShiftRepository shifts;

    @Transactional
    public WorkShift schedule(
            Long staffId,
            String campusId,
            String counterId,
            LocalDateTime startsAt,
            LocalDateTime endsAt,
            String notes) {
        if (startsAt == null
                || endsAt == null
                || !endsAt.isAfter(startsAt)
                || startsAt.isBefore(LocalDateTime.now())) {
            throw new IllegalArgumentException("Thời gian ca không hợp lệ hoặc đã qua.");
        }
        Duration duration = Duration.between(startsAt, endsAt);
        if (duration.compareTo(Duration.ofHours(1)) < 0
                || duration.compareTo(Duration.ofHours(12)) > 0) {
            throw new IllegalArgumentException("Ca làm việc cần dài từ 1 đến 12 giờ.");
        }
        if (notes != null && notes.length() > 255) {
            throw new IllegalArgumentException("Ghi chú ca làm tối đa 255 ký tự.");
        }
        var staff =
                accounts.findById(staffId)
                        .filter(
                                staffAccount ->
                                        staffAccount.isActive()
                                                && List.of("STAFF", "SUPERVISOR")
                                                        .contains(staffAccount.getRole()))
                        .orElseThrow(
                                () ->
                                        new IllegalArgumentException(
                                                "Chọn nhân viên đang hoạt động."));
        var campus =
                campuses.findById(campusId)
                        .filter(item -> item.isActive())
                        .orElseThrow(
                                () -> new IllegalArgumentException("Chọn cơ sở đang hoạt động."));
        if (staff.getCampus() != null && !staff.getCampus().getCampusId().equals(campusId)) {
            throw new IllegalArgumentException(
                    "Cơ sở ca làm phải trùng cơ sở được gán cho nhân viên.");
        }
        if (shifts.existsByStaff_AccountIdAndStatusAndStartsAtLessThanAndEndsAtGreaterThan(
                staffId, "SCHEDULED", endsAt, startsAt)) {
            throw new IllegalArgumentException("Nhân viên đã có ca trùng thời gian.");
        }

        var counter =
                (counterId == null || counterId.isBlank())
                        ? null
                        : counters.findById(counterId)
                                .filter(item -> item.getCampus().getCampusId().equals(campusId))
                                .orElseThrow(
                                        () ->
                                                new IllegalArgumentException(
                                                        "Quầy không thuộc cơ sở đã chọn."));
        if (counter != null) {
            if (!counter.isOpen() || counter.isPaused()) {
                throw new IllegalArgumentException(
                        "Chỉ xếp lịch tại quầy đang mở và không tạm dừng.");
            }
            if (shifts.existsByCounter_CounterIdAndStatusAndStartsAtLessThanAndEndsAtGreaterThan(
                    counterId, "SCHEDULED", endsAt, startsAt)) {
                throw new IllegalArgumentException("Quầy đã có ca trùng thời gian.");
            }
        }

        WorkShift shift = new WorkShift();
        shift.setStaff(staff);
        shift.setCampus(campus);
        shift.setCounter(counter);
        shift.setStartsAt(startsAt);
        shift.setEndsAt(endsAt);
        shift.setNotes(notes == null || notes.isBlank() ? null : notes.trim());
        shift.setStatus("SCHEDULED");
        shift.setCreatedAt(LocalDateTime.now());
        return shifts.save(shift);
    }

    @Transactional
    public void cancel(Long shiftId) {
        WorkShift shift =
                shifts.findById(shiftId)
                        .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy ca làm."));
        if (!"SCHEDULED".equals(shift.getStatus())) {
            throw new IllegalArgumentException("Chỉ hủy được ca đang xếp lịch.");
        }
        shift.setStatus("CANCELLED");
        shifts.save(shift);
    }
}
