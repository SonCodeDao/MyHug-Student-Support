package edu.myhug.academic.service;

import edu.myhug.academic.domain.AcademicAttendanceRecord;
import edu.myhug.academic.domain.AcademicCourse;
import edu.myhug.academic.domain.AcademicEnrollment;
import edu.myhug.academic.domain.AcademicSession;
import edu.myhug.academic.domain.AcademicStudent;
import edu.myhug.academic.domain.AcademicTerm;
import edu.myhug.academic.repository.AcademicAttendanceRecordRepository;
import edu.myhug.academic.repository.AcademicCourseRepository;
import edu.myhug.academic.repository.AcademicEnrollmentRepository;
import edu.myhug.academic.repository.AcademicSessionRepository;
import edu.myhug.academic.repository.AcademicStudentRepository;
import edu.myhug.academic.repository.AcademicTermRepository;
import edu.myhug.campus.domain.CampusRoom;
import edu.myhug.campus.repository.CampusRoomRepository;
import edu.myhug.domain.Account;
import edu.myhug.domain.Campus;
import edu.myhug.domain.Notification;
import edu.myhug.repository.AccountRepository;
import edu.myhug.repository.CampusRepository;
import edu.myhug.repository.NotificationRepository;
import edu.myhug.web.SessionUser;

import lombok.RequiredArgsConstructor;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AcademicCoordinationService {
    private static final Set<String> ATTENDANCE_STATUSES = Set.of("PRESENT", "ABSENT");

    private final AcademicSessionRepository sessions;
    private final AcademicAttendanceRecordRepository attendanceRecords;
    private final AcademicStudentRepository students;
    private final AcademicCourseRepository courses;
    private final AcademicTermRepository terms;
    private final AcademicEnrollmentRepository enrollments;
    private final AccountRepository accounts;
    private final CampusRepository campuses;
    private final CampusRoomRepository rooms;
    private final NotificationRepository notifications;

    @Transactional(readOnly = true)
    public SchedulePage schedulePage(
            SessionUser user, String requestedCampus, String requestedTerm, Long editId) {
        requireRegistrar(user);
        String campusId = scopedCampus(user, requestedCampus);
        List<Campus> availableCampuses =
                user.hasRole("ADMIN")
                        ? campuses.findByActiveTrueOrderByNameAsc()
                        : campuses.findById(user.campusId()).stream().toList();
        if (availableCampuses.isEmpty())
            throw new IllegalArgumentException("Tài khoản chưa được gắn cơ sở.");
        Campus campus =
                availableCampuses.stream()
                        .filter(item -> item.getCampusId().equals(campusId))
                        .findFirst()
                        .orElseThrow(() -> new IllegalArgumentException("Cơ sở không hợp lệ."));
        List<AcademicTerm> termOptions = terms.findAllByOrderByStartsOnDesc();
        String termId =
                requestedTerm == null || requestedTerm.isBlank()
                        ? termOptions.stream()
                                .filter(
                                        term ->
                                                (term.getStartsOn() == null
                                                                || !LocalDate.now()
                                                                        .isBefore(
                                                                                term.getStartsOn()))
                                                        && (term.getEndsOn() == null
                                                                || !LocalDate.now()
                                                                        .isAfter(term.getEndsOn())))
                                .findFirst()
                                .or(() -> termOptions.stream().findFirst())
                                .map(AcademicTerm::getTermId)
                                .orElse("")
                        : requestedTerm;
        if (!termId.isBlank()
                && termOptions.stream().noneMatch(term -> term.getTermId().equals(termId)))
            throw new IllegalArgumentException("Học kỳ không tồn tại.");

        Map<String, AcademicCourse> courseMap =
                courses.findAllByOrderByCourseCodeAsc().stream()
                        .collect(Collectors.toMap(AcademicCourse::getCourseCode, item -> item));
        Map<Long, Account> lecturerMap =
                accounts
                        .findByCampus_CampusIdAndRoleInAndActiveTrueOrderByFullNameAsc(
                                campusId, List.of("LECTURER"))
                        .stream()
                        .collect(Collectors.toMap(Account::getAccountId, item -> item));
        Map<String, String> campusNames =
                availableCampuses.stream()
                        .collect(Collectors.toMap(Campus::getCampusId, Campus::getName));
        List<AcademicStudent> campusStudents =
                students.findAll().stream()
                        .filter(student -> campusId.equals(student.getCampusId()))
                        .toList();
        Map<String, Integer> classSizes =
                campusStudents.stream()
                        .filter(student -> student.getClassName() != null)
                        .collect(
                                Collectors.groupingBy(
                                        AcademicStudent::getClassName,
                                        Collectors.collectingAndThen(
                                                Collectors.counting(), Math::toIntExact)));
        List<ClassOption> classOptions =
                campusStudents.stream()
                        .filter(student -> student.getClassName() != null)
                        .collect(
                                Collectors.toMap(
                                        AcademicStudent::getClassName,
                                        student ->
                                                new ClassOption(
                                                        student.getClassName(),
                                                        student.getProgramId(),
                                                        campusId),
                                        (first, ignored) -> first,
                                        java.util.TreeMap::new))
                        .values()
                        .stream()
                        .toList();
        Map<Long, Integer> attendanceCounts =
                attendanceRecords.findAll().stream()
                        .collect(
                                Collectors.groupingBy(
                                        AcademicAttendanceRecord::getSessionId,
                                        Collectors.collectingAndThen(
                                                Collectors.counting(), Math::toIntExact)));
        List<AcademicSession> matching =
                sessions.findAll().stream()
                        .filter(item -> campusId.equals(item.getCampusId()))
                        .filter(item -> termId.isBlank() || termId.equals(item.getTermId()))
                        .sorted(Comparator.comparing(AcademicSession::getStartsAt))
                        .toList();
        List<ScheduledItem> scheduledItems =
                matching.stream()
                        .map(
                                item ->
                                        new ScheduledItem(
                                                item,
                                                courseMap.get(item.getCourseCode()),
                                                lecturerMap.containsKey(item.getLecturerAccountId())
                                                        ? lecturerMap
                                                                .get(item.getLecturerAccountId())
                                                                .getFullName()
                                                        : item.getLecturer(),
                                                attendanceCounts.getOrDefault(
                                                        item.getSessionId(), 0),
                                                classSizes.getOrDefault(item.getClassName(), 0)))
                        .toList();
        AcademicSession editing =
                editId == null
                        ? null
                        : matching.stream()
                                .filter(item -> editId.equals(item.getSessionId()))
                                .findFirst()
                                .orElseThrow(
                                        () ->
                                                new IllegalArgumentException(
                                                        "Buổi học không tồn tại."));
        return new SchedulePage(
                campusId,
                campusNames,
                availableCampuses,
                termOptions,
                termId,
                courseMap.values().stream()
                        .sorted(Comparator.comparing(AcademicCourse::getCourseCode))
                        .toList(),
                classOptions,
                rooms.findByCampusIdOrderByCodeAsc(campusId),
                new ArrayList<>(lecturerMap.values()),
                scheduledItems,
                editing);
    }

    @Transactional
    public int schedule(SessionUser user, ScheduleCommand command) {
        requireRegistrar(user);
        String campusId = scopedCampus(user, command.campusId());
        if (command.editId() != null) {
            AcademicSession existing = sessions.findById(command.editId()).orElseThrow();
            requireCampusScope(user, existing.getCampusId());
            if (attendanceRecords.existsBySessionId(existing.getSessionId()))
                throw new IllegalArgumentException(
                        "Buổi đã điểm danh nên không thể sửa lịch. Hãy tạo yêu cầu điều chỉnh để"
                                + " lưu dấu vết.");
            validateCommand(command, campusId);
            apply(existing, command, campusId);
            validateConflict(existing, List.of());
            sessions.save(existing);
            notifyClass(existing, "Lịch học được cập nhật", scheduleNotice(existing));
            return 1;
        }
        validateCommand(command, campusId);
        LocalDate lastDate =
                command.repeatUntil() == null
                        ? command.startsAt().toLocalDate()
                        : command.repeatUntil();
        List<LocalDateTime> starts = new ArrayList<>();
        for (LocalDateTime start = command.startsAt();
                !start.toLocalDate().isAfter(lastDate);
                start = start.plusWeeks(1)) {
            starts.add(start);
            if (starts.size() > 16)
                throw new IllegalArgumentException("Một lần chỉ được xếp tối đa 16 buổi.");
        }
        if (starts.isEmpty()) throw new IllegalArgumentException("Ngày kết thúc lặp không hợp lệ.");
        List<AcademicSession> candidates = new ArrayList<>();
        for (LocalDateTime start : starts) {
            AcademicSession candidate = new AcademicSession();
            apply(candidate, command, campusId);
            candidate.setStartsAt(start);
            candidate.setEndsAt(
                    start.plus(java.time.Duration.between(command.startsAt(), command.endsAt())));
            validateConflict(candidate, candidates);
            candidates.add(candidate);
        }
        sessions.saveAll(candidates);
        candidates.forEach(item -> notifyClass(item, "Lịch học mới", scheduleNotice(item)));
        return candidates.size();
    }

    @Transactional
    public void cancel(SessionUser user, Long sessionId) {
        requireRegistrar(user);
        AcademicSession session = sessions.findById(sessionId).orElseThrow();
        requireCampusScope(user, session.getCampusId());
        if (attendanceRecords.existsBySessionId(sessionId))
            throw new IllegalArgumentException(
                    "Buổi đã có điểm danh. Không thể hủy để tránh làm sai hồ sơ; hãy thông báo điều"
                            + " chỉnh cho lớp.");
        session.setStatus("CANCELLED");
        sessions.save(session);
        notifyClass(
                session,
                "Buổi học đã hủy",
                "Buổi " + scheduleNotice(session) + " đã được Phòng Đào tạo hủy.");
    }

    @Transactional(readOnly = true)
    public List<ScheduledItem> lecturerSchedule(SessionUser user) {
        requireLecturer(user);
        Map<String, AcademicCourse> courseMap =
                courses.findAll().stream()
                        .collect(Collectors.toMap(AcademicCourse::getCourseCode, item -> item));
        Map<Long, Integer> attendanceCounts =
                attendanceRecords.findAll().stream()
                        .collect(
                                Collectors.groupingBy(
                                        AcademicAttendanceRecord::getSessionId,
                                        Collectors.collectingAndThen(
                                                Collectors.counting(), Math::toIntExact)));
        Map<String, Integer> classSizes =
                students.findAll().stream()
                        .filter(student -> student.getClassName() != null)
                        .collect(
                                Collectors.groupingBy(
                                        student ->
                                                student.getCampusId()
                                                        + "|"
                                                        + student.getClassName(),
                                        Collectors.collectingAndThen(
                                                Collectors.counting(), Math::toIntExact)));
        return sessions.findAll().stream()
                .filter(item -> Objects.equals(item.getLecturerAccountId(), user.accountId()))
                .filter(item -> !"CANCELLED".equals(item.getStatus()))
                .sorted(Comparator.comparing(AcademicSession::getStartsAt))
                .map(
                        item ->
                                new ScheduledItem(
                                        item,
                                        courseMap.get(item.getCourseCode()),
                                        user.fullName(),
                                        attendanceCounts.getOrDefault(item.getSessionId(), 0),
                                        classSizes.getOrDefault(
                                                item.getCampusId() + "|" + item.getClassName(), 0)))
                .toList();
    }

    @Transactional(readOnly = true)
    public AttendancePage attendancePage(SessionUser user, Long sessionId) {
        requireLecturer(user);
        AcademicSession session = assignedSession(user, sessionId);
        if ("CANCELLED".equals(session.getStatus()))
            throw new IllegalArgumentException("Buổi học đã hủy, không thể điểm danh.");
        List<AcademicStudent> roster =
                students.findByClassNameAndCampusIdOrderByStudentCodeAsc(
                        session.getClassName(), session.getCampusId());
        Map<String, AcademicAttendanceRecord> recorded =
                attendanceRecords.findBySessionIdOrderByStudentCodeAsc(sessionId).stream()
                        .collect(
                                Collectors.toMap(
                                        AcademicAttendanceRecord::getStudentCode, item -> item));
        List<AttendanceRow> rows =
                roster.stream()
                        .map(
                                student -> {
                                    AcademicAttendanceRecord record =
                                            recorded.get(student.getStudentCode());
                                    return new AttendanceRow(
                                            student,
                                            record == null ? "" : record.getStatus(),
                                            record == null ? "" : record.getNote());
                                })
                        .toList();
        return new AttendancePage(session, rows, recorded.size());
    }

    @Transactional
    public void saveAttendance(SessionUser user, Long sessionId, Map<String, String> submitted) {
        requireLecturer(user);
        AcademicSession session = assignedSession(user, sessionId);
        if ("CANCELLED".equals(session.getStatus()))
            throw new IllegalArgumentException("Buổi học đã hủy, không thể điểm danh.");
        Map<String, AcademicStudent> roster =
                students
                        .findByClassNameAndCampusIdOrderByStudentCodeAsc(
                                session.getClassName(), session.getCampusId())
                        .stream()
                        .collect(Collectors.toMap(AcademicStudent::getStudentCode, item -> item));
        if (roster.isEmpty())
            throw new IllegalArgumentException("Lớp chưa có danh sách sinh viên.");
        LocalDateTime now = LocalDateTime.now();
        for (AcademicStudent student : roster.values()) {
            String status = submitted.get("status_" + student.getStudentCode());
            if (status == null || !ATTENDANCE_STATUSES.contains(status))
                throw new IllegalArgumentException("Chọn trạng thái cho từng sinh viên trong lớp.");
            String note = submitted.getOrDefault("note_" + student.getStudentCode(), "").trim();
            if (note.length() > 300)
                throw new IllegalArgumentException("Ghi chú điểm danh tối đa 300 ký tự.");
            AcademicAttendanceRecord old =
                    attendanceRecords
                            .findBySessionIdAndStudentCode(sessionId, student.getStudentCode())
                            .orElse(null);
            adjustEnrollment(
                    student.getStudentCode(),
                    session,
                    old == null ? null : old.getStatus(),
                    status);
            AcademicAttendanceRecord record = old == null ? new AcademicAttendanceRecord() : old;
            record.setSessionId(sessionId);
            record.setStudentCode(student.getStudentCode());
            record.setStatus(status);
            record.setNote(note.isBlank() ? null : note);
            record.setRecordedAt(now);
            record.setRecordedByAccountId(user.accountId());
            attendanceRecords.save(record);
        }
        notifyClass(
                session,
                "Điểm danh đã cập nhật",
                "Giảng viên đã cập nhật điểm danh cho "
                        + courseLabel(session)
                        + " ngày "
                        + session.getStartsAt().toLocalDate()
                        + ". Vào Học vụ → Điểm danh để xem số buổi của bạn.");
    }

    private void validateCommand(ScheduleCommand command, String campusId) {
        if (command.className() == null || command.className().isBlank())
            throw new IllegalArgumentException("Chọn lớp học.");
        List<AcademicStudent> roster =
                students.findByClassNameAndCampusIdOrderByStudentCodeAsc(
                        command.className().trim(), campusId);
        if (roster.isEmpty()) throw new IllegalArgumentException("Lớp không thuộc cơ sở đã chọn.");
        if (command.startsAt() == null
                || command.endsAt() == null
                || !command.endsAt().isAfter(command.startsAt()))
            throw new IllegalArgumentException("Giờ kết thúc phải sau giờ bắt đầu.");
        long minutes = java.time.Duration.between(command.startsAt(), command.endsAt()).toMinutes();
        if (minutes < 30 || minutes > 360)
            throw new IllegalArgumentException("Thời lượng buổi học phải từ 30 phút đến 6 giờ.");
        if (command.startsAt().isBefore(LocalDateTime.now().minusMinutes(5)))
            throw new IllegalArgumentException("Chỉ xếp lịch từ thời điểm hiện tại trở đi.");
        AcademicTerm term =
                terms.findById(command.termId())
                        .orElseThrow(() -> new IllegalArgumentException("Chọn học kỳ."));
        if (term.getStartsOn() != null
                && command.startsAt().toLocalDate().isBefore(term.getStartsOn()))
            throw new IllegalArgumentException("Ngày học nằm trước thời gian của học kỳ.");
        if (term.getEndsOn() != null && command.startsAt().toLocalDate().isAfter(term.getEndsOn()))
            throw new IllegalArgumentException("Ngày học nằm sau thời gian của học kỳ.");
        AcademicCourse course =
                courses.findById(command.courseCode())
                        .orElseThrow(() -> new IllegalArgumentException("Chọn học phần."));
        String programId = roster.get(0).getProgramId();
        if (course.getProgramId() != null && !course.getProgramId().equals(programId))
            throw new IllegalArgumentException("Học phần không thuộc chương trình của lớp.");
        CampusRoom room =
                rooms.findByCampusIdAndCode(campusId, command.room())
                        .orElseThrow(
                                () -> new IllegalArgumentException("Chọn phòng đang thuộc cơ sở."));
        if (room.getCapacity() > 0 && roster.size() > room.getCapacity())
            throw new IllegalArgumentException(
                    "Sĩ số lớp vượt sức chứa phòng " + room.getCode() + ".");
        Account lecturer =
                accounts.findById(command.lecturerAccountId())
                        .filter(item -> item.isActive() && item.getRole().equals("LECTURER"))
                        .orElseThrow(
                                () ->
                                        new IllegalArgumentException(
                                                "Chọn giảng viên đang hoạt động."));
        if (lecturer.getCampus() != null && !campusId.equals(lecturer.getCampus().getCampusId()))
            throw new IllegalArgumentException("Giảng viên đang thuộc cơ sở khác.");
        if (command.repeatUntil() != null) {
            if (command.repeatUntil().isBefore(command.startsAt().toLocalDate()))
                throw new IllegalArgumentException(
                        "Ngày kết thúc lặp phải từ ngày bắt đầu trở đi.");
            if (command.repeatUntil().isAfter(command.startsAt().toLocalDate().plusWeeks(15)))
                throw new IllegalArgumentException("Khoảng lặp tối đa là 16 tuần.");
        }
    }

    private void apply(AcademicSession session, ScheduleCommand command, String campusId) {
        Account lecturer = accounts.findById(command.lecturerAccountId()).orElseThrow();
        session.setClassName(command.className().trim());
        session.setCourseCode(command.courseCode());
        session.setTermId(command.termId());
        session.setCampusId(campusId);
        session.setStartsAt(command.startsAt());
        session.setEndsAt(command.endsAt());
        session.setRoom(command.room());
        session.setLecturer(lecturer.getFullName());
        session.setLecturerAccountId(lecturer.getAccountId());
        session.setStatus("SCHEDULED");
    }

    private void validateConflict(AcademicSession candidate, List<AcademicSession> batch) {
        List<AcademicSession> existing = new ArrayList<>(sessions.findAll());
        existing.addAll(batch);
        for (AcademicSession other : existing) {
            if (other.getSessionId() != null
                    && Objects.equals(other.getSessionId(), candidate.getSessionId())) continue;
            if ("CANCELLED".equals(other.getStatus())
                    || !Objects.equals(other.getCampusId(), candidate.getCampusId())
                    || !overlap(
                            candidate.getStartsAt(),
                            candidate.getEndsAt(),
                            other.getStartsAt(),
                            other.getEndsAt())) continue;
            boolean sameRoom = Objects.equals(other.getRoom(), candidate.getRoom());
            boolean sameClass = Objects.equals(other.getClassName(), candidate.getClassName());
            boolean sameLecturer =
                    candidate.getLecturerAccountId() != null
                            && Objects.equals(
                                    other.getLecturerAccountId(), candidate.getLecturerAccountId());
            if (sameRoom || sameClass || sameLecturer) {
                String cause =
                        sameRoom
                                ? "phòng " + candidate.getRoom()
                                : sameClass
                                        ? "lớp " + candidate.getClassName()
                                        : "giảng viên " + candidate.getLecturer();
                throw new IllegalArgumentException(
                        "Trùng lịch với " + cause + " (" + other.getStartsAt() + ").");
            }
        }
    }

    private boolean overlap(
            LocalDateTime aStart, LocalDateTime aEnd, LocalDateTime bStart, LocalDateTime bEnd) {
        return aStart.isBefore(bEnd) && bStart.isBefore(aEnd);
    }

    private void adjustEnrollment(
            String studentCode, AcademicSession session, String oldStatus, String newStatus) {
        // Existing demo attendance totals predate individual lesson records. Keep historical
        // sessions auditable without counting the seeded aggregate twice.
        if (session.getStartsAt().toLocalDate().isBefore(LocalDate.now())) return;
        AcademicEnrollment enrollment =
                enrollments
                        .findByStudentCodeOrderByTermIdDescCourseCodeAscAttemptDesc(studentCode)
                        .stream()
                        .filter(item -> session.getTermId().equals(item.getTermId()))
                        .filter(item -> session.getCourseCode().equals(item.getCourseCode()))
                        .filter(item -> "IN_PROGRESS".equals(item.getStatus()))
                        .findFirst()
                        .orElse(null);
        if (enrollment == null) return;
        if (contributes(oldStatus)) {
            enrollment.setSessionsHeld(Math.max(0, enrollment.getSessionsHeld() - 1));
            if (isPresent(oldStatus))
                enrollment.setSessionsAttended(Math.max(0, enrollment.getSessionsAttended() - 1));
            else enrollment.setSessionsAbsent(Math.max(0, enrollment.getSessionsAbsent() - 1));
        }
        if (contributes(newStatus)) {
            enrollment.setSessionsHeld(enrollment.getSessionsHeld() + 1);
            if (isPresent(newStatus))
                enrollment.setSessionsAttended(enrollment.getSessionsAttended() + 1);
            else enrollment.setSessionsAbsent(enrollment.getSessionsAbsent() + 1);
        }
        if (enrollment.getSessionsHeld() > 0)
            enrollment.setAttendance(
                    BigDecimal.valueOf(enrollment.getSessionsAttended())
                            .multiply(BigDecimal.valueOf(100))
                            .divide(
                                    BigDecimal.valueOf(enrollment.getSessionsHeld()),
                                    2,
                                    RoundingMode.HALF_UP));
        else enrollment.setAttendance(null);
    }

    private boolean contributes(String status) {
        return status != null;
    }

    private boolean isPresent(String status) {
        return "PRESENT".equals(status);
    }

    private void notifyClass(AcademicSession session, String title, String body) {
        students
                .findByClassNameAndCampusIdOrderByStudentCodeAsc(
                        session.getClassName(), session.getCampusId())
                .stream()
                .map(AcademicStudent::getAccountId)
                .filter(Objects::nonNull)
                .distinct()
                .map(accounts::findById)
                .flatMap(java.util.Optional::stream)
                .forEach(
                        account -> {
                            Notification notification = new Notification();
                            notification.setAccount(account);
                            notification.setTitle(title);
                            notification.setBody(body);
                            notification.setCreatedAt(LocalDateTime.now());
                            notification.setActionUrl("/student/academics?view=schedule");
                            notifications.save(notification);
                        });
    }

    private String scheduleNotice(AcademicSession session) {
        return courseLabel(session)
                + " · "
                + session.getClassName()
                + " · "
                + session.getStartsAt()
                + " · Phòng "
                + session.getRoom()
                + " · "
                + session.getLecturer();
    }

    private String courseLabel(AcademicSession session) {
        return courses.findById(session.getCourseCode())
                .map(course -> course.getCourseCode() + " " + course.getName())
                .orElse(session.getCourseCode());
    }

    private AcademicSession assignedSession(SessionUser user, Long sessionId) {
        AcademicSession session = sessions.findById(sessionId).orElseThrow();
        if (!Objects.equals(session.getLecturerAccountId(), user.accountId()))
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN, "Buổi học không được phân công cho bạn.");
        return session;
    }

    private String scopedCampus(SessionUser user, String requestedCampus) {
        if (user.hasRole("ADMIN")) {
            if (requestedCampus == null || requestedCampus.isBlank())
                return campuses.findByActiveTrueOrderByNameAsc().stream()
                        .findFirst()
                        .map(Campus::getCampusId)
                        .orElseThrow(
                                () -> new IllegalArgumentException("Chưa có cơ sở hoạt động."));
            return requestedCampus;
        }
        if (user.campusId() == null || user.campusId().isBlank())
            throw new IllegalArgumentException("Tài khoản quản lý chưa được gắn cơ sở.");
        return user.campusId();
    }

    private void requireCampusScope(SessionUser user, String campusId) {
        if (!user.hasRole("ADMIN") && !Objects.equals(user.campusId(), campusId))
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN, "Bạn không có quyền quản lý cơ sở này.");
    }

    private void requireRegistrar(SessionUser user) {
        if (user == null || !user.canReviewAcademicChanges())
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    }

    private void requireLecturer(SessionUser user) {
        if (user == null || !user.hasRole("LECTURER"))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    }

    public record ScheduleCommand(
            Long editId,
            String campusId,
            String className,
            String courseCode,
            String termId,
            String room,
            Long lecturerAccountId,
            LocalDateTime startsAt,
            LocalDateTime endsAt,
            LocalDate repeatUntil) {}

    public record ClassOption(String className, String programId, String campusId) {}

    public record ScheduledItem(
            AcademicSession session,
            AcademicCourse course,
            String lecturerName,
            int attendanceCount,
            int rosterSize) {}

    public record SchedulePage(
            String campusId,
            Map<String, String> campusNames,
            List<Campus> campuses,
            List<AcademicTerm> terms,
            String termId,
            List<AcademicCourse> courses,
            List<ClassOption> classes,
            List<CampusRoom> rooms,
            List<Account> lecturers,
            List<ScheduledItem> items,
            AcademicSession editing) {}

    public record AttendanceRow(AcademicStudent student, String status, String note) {}

    public record AttendancePage(
            AcademicSession session, List<AttendanceRow> rows, int recordedCount) {}
}
