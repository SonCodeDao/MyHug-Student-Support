package edu.myhug.academic.service;

import edu.myhug.academic.domain.*;
import edu.myhug.academic.repository.*;
import edu.myhug.domain.Notification;
import edu.myhug.repository.AccountRepository;
import edu.myhug.repository.NotificationRepository;
import edu.myhug.web.SessionUser;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.TextStyle;
import java.util.*;

@Service
@RequiredArgsConstructor
public class AcademicRegistrationService {
    private static final String ENROLLED = "ENROLLED";
    private static final String PENDING = "PENDING";
    private final AcademicStudentRepository students;
    private final AcademicCourseRepository courses;
    private final AcademicTermRepository terms;
    private final AcademicEnrollmentRepository grades;
    private final AcademicSectionRepository sections;
    private final AcademicCourseRegistrationRepository registrations;
    private final AcademicScheduleChangeRepository changes;
    private final GradeCalculator calculator;
    private final AccountRepository accounts;
    private final NotificationRepository notifications;

    @Transactional(readOnly = true)
    public Dashboard dashboard(SessionUser user) {
        var student = student(user);
        var term =
                registrationTerm()
                        .orElseGet(
                                () ->
                                        terms.findAllByOrderByStartsOnDesc().stream()
                                                .filter(t -> "CURRENT".equals(t.getStatus()))
                                                .findFirst()
                                                .orElse(null));
        if (term == null) return new Dashboard(null, List.of(), List.of(), List.of());
        var allowed =
                courses
                        .findByProgramIdOrProgramIdIsNullOrderByCourseCodeAsc(
                                student.getProgramId())
                        .stream()
                        .collect(
                                java.util.stream.Collectors.toMap(
                                        AcademicCourse::getCourseCode, c -> c));
        var enrolled =
                registrations.findByStudentCodeAndTermIdAndStatusOrderByCreatedAtAsc(
                        student.getStudentCode(), term.getTermId(), ENROLLED);
        Set<String> registeredCodes = new HashSet<>();
        for (var registration : enrolled) {
            var section = sections.findById(registration.getSectionCode()).orElse(null);
            if (section != null) registeredCodes.add(section.getCourseCode());
        }
        var options =
                "REGISTRATION".equals(term.getStatus())
                        ? sections
                                .findByTermIdAndCampusIdAndActiveTrueOrderByDayOfWeekAscStartsAtAsc(
                                        term.getTermId(), student.getCampusId())
                                .stream()
                                .filter(s -> allowed.containsKey(s.getCourseCode()))
                                .map(
                                        s ->
                                                new SectionOption(
                                                        s,
                                                        allowed.get(s.getCourseCode()),
                                                        dayName(s.getDayOfWeek()),
                                                        registrations.countBySectionCodeAndStatus(
                                                                s.getSectionCode(), ENROLLED),
                                                        registeredCodes.contains(
                                                                s.getCourseCode())))
                                .toList()
                        : List.<SectionOption>of();
        var registrationViews =
                enrolled.stream()
                        .map(
                                r -> {
                                    var section =
                                            sections.findById(r.getSectionCode()).orElse(null);
                                    if (section == null
                                            || !allowed.containsKey(section.getCourseCode()))
                                        return null;
                                    var alternatives =
                                            sections
                                                    .findByTermIdAndCampusIdAndActiveTrueOrderByDayOfWeekAscStartsAtAsc(
                                                            term.getTermId(), student.getCampusId())
                                                    .stream()
                                                    .filter(
                                                            s ->
                                                                    s.getCourseCode()
                                                                                    .equals(
                                                                                            section
                                                                                                    .getCourseCode())
                                                                            && !s.getSectionCode()
                                                                                    .equals(
                                                                                            section
                                                                                                    .getSectionCode()))
                                                    .toList();
                                    return new RegistrationEntry(
                                            r,
                                            allowed.get(section.getCourseCode()),
                                            section,
                                            alternatives);
                                })
                        .filter(Objects::nonNull)
                        .toList();
        var requestViews =
                changes.findByStudentCodeOrderByCreatedAtDesc(student.getStudentCode()).stream()
                        .limit(20)
                        .map(
                                change -> {
                                    var from =
                                            sections.findById(change.getFromSectionCode())
                                                    .orElse(null);
                                    var to =
                                            sections.findById(change.getToSectionCode())
                                                    .orElse(null);
                                    var course =
                                            from == null ? null : allowed.get(from.getCourseCode());
                                    return from == null || to == null || course == null
                                            ? null
                                            : new ChangeEntry(change, course, from, to);
                                })
                        .filter(Objects::nonNull)
                        .toList();
        return new Dashboard(term, options, registrationViews, requestViews);
    }

    @Transactional
    public void register(String sectionCode, SessionUser user) {
        var student = student(user);
        var term =
                registrationTerm()
                        .orElseThrow(
                                () ->
                                        new IllegalArgumentException(
                                                "Hiện không trong đợt đăng ký học phần."));
        var section = section(sectionCode);
        validateSection(section, term, student);
        var course = courseFor(student, section.getCourseCode());
        ensurePrerequisite(student, course);
        var active =
                registrations.findByStudentCodeAndTermIdAndStatusOrderByCreatedAtAsc(
                        student.getStudentCode(), term.getTermId(), ENROLLED);
        for (var current : active) {
            var currentSection = sections.findById(current.getSectionCode()).orElse(null);
            if (currentSection == null) continue;
            if (currentSection.getCourseCode().equals(course.getCourseCode()))
                throw new IllegalArgumentException("Bạn đã đăng ký học phần này trong học kỳ.");
            if (overlaps(currentSection, section))
                throw new IllegalArgumentException(
                        "Lớp học phần bị trùng lịch với "
                                + currentSection.getCourseCode()
                                + " ("
                                + dayName(section.getDayOfWeek())
                                + ").");
        }
        int totalCredits =
                active.stream()
                        .map(r -> sections.findById(r.getSectionCode()).orElse(null))
                        .filter(Objects::nonNull)
                        .map(s -> courses.findById(s.getCourseCode()).orElse(null))
                        .filter(Objects::nonNull)
                        .mapToInt(AcademicCourse::getCredits)
                        .sum();
        if (totalCredits + course.getCredits() > 24)
            throw new IllegalArgumentException(
                    "Tổng đăng ký vượt giới hạn mô phỏng 24 tín chỉ mỗi kỳ.");
        ensureSeat(section);
        var registration = new AcademicCourseRegistration();
        registration.setStudentCode(student.getStudentCode());
        registration.setTermId(term.getTermId());
        registration.setSectionCode(section.getSectionCode());
        registration.setCreatedAt(LocalDateTime.now());
        registration.setStatus(ENROLLED);
        registrations.save(registration);
    }

    @Transactional
    public void requestChange(
            long registrationId, String targetSectionCode, String reason, SessionUser user) {
        var student = student(user);
        var term =
                registrationTerm()
                        .orElseThrow(
                                () ->
                                        new IllegalArgumentException(
                                                "Đợt điều chỉnh lớp học phần đã đóng."));
        var registration =
                registrations
                        .findByRegistrationIdAndStudentCodeAndStatus(
                                registrationId, student.getStudentCode(), ENROLLED)
                        .orElseThrow(
                                () ->
                                        new IllegalArgumentException(
                                                "Không tìm thấy lớp đã đăng ký của bạn."));
        var current = section(registration.getSectionCode());
        var target = section(targetSectionCode);
        validateSection(current, term, student);
        validateSection(target, term, student);
        if (!current.getCourseCode().equals(target.getCourseCode()))
            throw new IllegalArgumentException("Chỉ được đổi sang lớp khác của cùng học phần.");
        if (current.getSectionCode().equals(target.getSectionCode()))
            throw new IllegalArgumentException("Đây đã là lớp hiện tại của bạn.");
        if (reason == null || reason.trim().length() < 8 || reason.trim().length() > 500)
            throw new IllegalArgumentException("Lý do cần từ 8 đến 500 ký tự.");
        if (changes.existsByRegistrationIdAndStatus(registrationId, PENDING))
            throw new IllegalArgumentException("Yêu cầu đổi lớp này đang chờ Phòng Đào tạo duyệt.");
        ensureSeat(target);
        ensureNoConflict(student, term.getTermId(), target, registrationId);
        var request = new AcademicScheduleChangeRequest();
        request.setRegistrationId(registrationId);
        request.setStudentCode(student.getStudentCode());
        request.setFromSectionCode(current.getSectionCode());
        request.setToSectionCode(target.getSectionCode());
        request.setReason(reason.trim());
        request.setStatus(PENDING);
        request.setCreatedAt(LocalDateTime.now());
        changes.save(request);
    }

    @Transactional(readOnly = true)
    public List<ReviewEntry> pendingChanges(SessionUser manager) {
        requireRegistrar(manager);
        return changes.findByStatusOrderByCreatedAtAsc(PENDING).stream()
                .map(
                        change -> {
                            var student = students.findById(change.getStudentCode()).orElse(null);
                            var from = sections.findById(change.getFromSectionCode()).orElse(null);
                            var to = sections.findById(change.getToSectionCode()).orElse(null);
                            var course =
                                    from == null
                                            ? null
                                            : courses.findById(from.getCourseCode()).orElse(null);
                            if (student == null
                                    || from == null
                                    || to == null
                                    || course == null
                                    || (!manager.hasRole("ADMIN")
                                            && !Objects.equals(
                                                    manager.campusId(), student.getCampusId())))
                                return null;
                            return new ReviewEntry(change, student, course, from, to);
                        })
                .filter(Objects::nonNull)
                .toList();
    }

    @Transactional
    public void decide(long requestId, boolean approve, String note, SessionUser manager) {
        requireRegistrar(manager);
        var request =
                changes.findByRequestIdAndStatus(requestId, PENDING)
                        .orElseThrow(
                                () ->
                                        new IllegalArgumentException(
                                                "Yêu cầu đã được xử lý hoặc không còn tồn tại."));
        var student =
                students.findById(request.getStudentCode())
                        .orElseThrow(
                                () ->
                                        new IllegalArgumentException(
                                                "Không tìm thấy hồ sơ sinh viên."));
        if (!manager.hasRole("ADMIN") && !Objects.equals(manager.campusId(), student.getCampusId()))
            throw new IllegalArgumentException("Yêu cầu thuộc cơ sở khác.");
        if (note == null || note.trim().length() < 4 || note.trim().length() > 500)
            throw new IllegalArgumentException("Ghi chú quyết định cần từ 4 đến 500 ký tự.");
        var registration =
                registrations
                        .findById(request.getRegistrationId())
                        .orElseThrow(() -> new IllegalArgumentException("Đăng ký lớp đã bị xóa."));
        if (!registration.getStudentCode().equals(student.getStudentCode())
                || !ENROLLED.equals(registration.getStatus()))
            throw new IllegalArgumentException("Đăng ký không còn ở trạng thái có thể đổi lớp.");
        var target = section(request.getToSectionCode());
        if (approve) {
            var term =
                    terms.findById(target.getTermId())
                            .orElseThrow(
                                    () -> new IllegalArgumentException("Không tìm thấy học kỳ."));
            validateSection(target, term, student);
            ensureSeat(target);
            ensureNoConflict(student, term.getTermId(), target, registration.getRegistrationId());
            registration.setSectionCode(target.getSectionCode());
            registrations.save(registration);
            request.setStatus("APPROVED");
        } else request.setStatus("REJECTED");
        request.setDecisionNote(note.trim());
        request.setReviewerAccountId(manager.accountId());
        request.setDecidedAt(LocalDateTime.now());
        changes.save(request);
        notifyStudent(
                student,
                request.getStatus().equals("APPROVED")
                        ? "Yêu cầu đổi lớp đã được duyệt"
                        : "Yêu cầu đổi lớp chưa được duyệt",
                "Yêu cầu " + request.getRequestId() + ": " + note.trim());
    }

    @Transactional(readOnly = true)
    public String assistantAnswer(
            edu.myhug.academic.service.SchoolQuestionPolicy.Intent intent, SessionUser user) {
        var data = dashboard(user);
        if (intent == SchoolQuestionPolicy.Intent.REGISTRATION) {
            if (data.term() == null || !"REGISTRATION".equals(data.term().getStatus()))
                return "Hiện không có đợt đăng ký tín chỉ đang mở. Mở trang Đăng ký tín chỉ để xem"
                        + " đợt kế tiếp và các thông báo của Phòng Đào tạo.";
            var available =
                    data.options().stream()
                            .filter(
                                    o ->
                                            !o.courseRegistered()
                                                    && o.taken() < o.section().getCapacity())
                            .toList();
            String sample =
                    available.stream()
                            .limit(5)
                            .map(
                                    o ->
                                            o.course().getCourseCode()
                                                    + " "
                                                    + o.course().getName()
                                                    + " ("
                                                    + o.course().getCredits()
                                                    + " tín chỉ)")
                            .collect(java.util.stream.Collectors.joining("; "));
            return "Đợt "
                    + data.term().getName()
                    + " đang mở. Có "
                    + available.size()
                    + " lớp còn chỗ phù hợp chương trình và cơ sở của bạn. "
                    + (sample.isBlank()
                            ? "Chưa có lớp còn chỗ trong danh mục hiện tại."
                            : "Một số học phần: " + sample + ". ")
                    + "Trang đăng ký kiểm tra tiên quyết, trùng lịch, sĩ số và giới hạn 24 tín chỉ;"
                    + " bạn xem lại lớp rồi tự xác nhận đăng ký.";
        }
        if (data.registrations().isEmpty())
            return "Bạn chưa có lớp học phần được đăng ký trong đợt hiện tại. Hãy chọn lớp trước;"
                    + " sau đó trang này sẽ cho gửi yêu cầu đổi sang ca khác của cùng môn.";
        long pending =
                data.changes().stream()
                        .filter(c -> PENDING.equals(c.request().getStatus()))
                        .count();
        String current =
                data.registrations().stream()
                        .limit(6)
                        .map(e -> e.course().getCourseCode() + " · " + e.section().getSectionCode())
                        .collect(java.util.stream.Collectors.joining("; "));
        return "Các lớp hiện tại của bạn: "
                + current
                + ". Có "
                + pending
                + " yêu cầu đổi lớp đang chờ Phòng Đào tạo. Mở trang Đăng ký tín chỉ để chọn lớp"
                + " khác cùng môn và gửi lý do; đổi lớp chỉ có hiệu lực sau khi được duyệt.";
    }

    private AcademicStudent student(SessionUser user) {
        if (user == null || !user.hasRole("STUDENT"))
            throw new IllegalArgumentException("Chỉ sinh viên được đăng ký học phần.");
        return students.findByAccountId(user.accountId())
                .orElseThrow(() -> new IllegalArgumentException("Tài khoản chưa có hồ sơ học vụ."));
    }

    private void requireRegistrar(SessionUser user) {
        if (user == null || !user.canReviewAcademicChanges())
            throw new IllegalArgumentException(
                    "Chỉ quản lý Phòng Đào tạo mới được duyệt yêu cầu đổi lớp.");
    }

    private Optional<AcademicTerm> registrationTerm() {
        return terms.findAllByOrderByStartsOnDesc().stream()
                .filter(t -> "REGISTRATION".equals(t.getStatus()))
                .findFirst();
    }

    private AcademicSection section(String code) {
        return sections.findById(code)
                .filter(AcademicSection::isActive)
                .orElseThrow(
                        () -> new IllegalArgumentException("Không tìm thấy lớp học phần đang mở."));
    }

    private AcademicCourse courseFor(AcademicStudent student, String code) {
        var course =
                courses.findById(code)
                        .orElseThrow(
                                () -> new IllegalArgumentException("Không tìm thấy học phần."));
        if (course.getProgramId() != null && !course.getProgramId().equals(student.getProgramId()))
            throw new IllegalArgumentException("Học phần không thuộc chương trình của bạn.");
        return course;
    }

    private void validateSection(
            AcademicSection section, AcademicTerm term, AcademicStudent student) {
        if (!section.getTermId().equals(term.getTermId())
                || !section.getCampusId().equals(student.getCampusId()))
            throw new IllegalArgumentException(
                    "Lớp học phần không thuộc đợt đăng ký hoặc cơ sở của bạn.");
        courseFor(student, section.getCourseCode());
    }

    private void ensurePrerequisite(AcademicStudent student, AcademicCourse course) {
        String prerequisite = course.getPrerequisiteCode();
        if (prerequisite == null || prerequisite.isBlank()) return;
        var prior =
                grades
                        .findByStudentCodeOrderByTermIdDescCourseCodeAscAttemptDesc(
                                student.getStudentCode())
                        .stream()
                        .filter(
                                g ->
                                        g.getCourseCode().equals(prerequisite)
                                                && "COMPLETED".equals(g.getStatus()))
                        .anyMatch(
                                g -> {
                                    var prerequisiteCourse =
                                            courses.findById(prerequisite).orElse(null);
                                    return prerequisiteCourse != null
                                            && g.getCourseworkScore() != null
                                            && g.getExamScore() != null
                                            && calculator
                                                    .calculate(
                                                            g.getCourseworkScore(),
                                                            g.getExamScore(),
                                                            g.getAttendance(),
                                                            prerequisiteCourse)
                                                    .passed();
                                });
        if (!prior)
            throw new IllegalArgumentException(
                    "Bạn cần hoàn tất học phần tiên quyết " + prerequisite + " trước khi đăng ký.");
    }

    private void ensureSeat(AcademicSection section) {
        if (registrations.countBySectionCodeAndStatus(section.getSectionCode(), ENROLLED)
                >= section.getCapacity())
            throw new IllegalArgumentException("Lớp học phần đã đủ chỗ. Hãy chọn lớp khác.");
    }

    private void ensureNoConflict(
            AcademicStudent student,
            String termId,
            AcademicSection target,
            Long ignoreRegistration) {
        for (var current :
                registrations.findByStudentCodeAndTermIdAndStatusOrderByCreatedAtAsc(
                        student.getStudentCode(), termId, ENROLLED)) {
            if (Objects.equals(current.getRegistrationId(), ignoreRegistration)) continue;
            var section = sections.findById(current.getSectionCode()).orElse(null);
            if (section != null && overlaps(section, target))
                throw new IllegalArgumentException(
                        "Lịch bị trùng với học phần "
                                + section.getCourseCode()
                                + " vào "
                                + dayName(target.getDayOfWeek())
                                + ".");
        }
    }

    private boolean overlaps(AcademicSection left, AcademicSection right) {
        return left.getDayOfWeek() == right.getDayOfWeek()
                && left.getStartsAt().isBefore(right.getEndsAt())
                && right.getStartsAt().isBefore(left.getEndsAt());
    }

    private String dayName(int day) {
        try {
            return java.time.DayOfWeek.of(day)
                    .getDisplayName(TextStyle.FULL, Locale.forLanguageTag("vi"));
        } catch (RuntimeException invalid) {
            return "ngày " + day;
        }
    }

    private void notifyStudent(AcademicStudent student, String title, String body) {
        accounts.findById(student.getAccountId())
                .ifPresent(
                        account -> {
                            var notification = new Notification();
                            notification.setAccount(account);
                            notification.setTitle(title);
                            notification.setBody(body);
                            notification.setCreatedAt(LocalDateTime.now());
                            notification.setActionUrl("/student/academics?view=registration");
                            notifications.save(notification);
                        });
    }

    public record Dashboard(
            AcademicTerm term,
            List<SectionOption> options,
            List<RegistrationEntry> registrations,
            List<ChangeEntry> changes) {}

    public record SectionOption(
            AcademicSection section,
            AcademicCourse course,
            String dayName,
            long taken,
            boolean courseRegistered) {}

    public record RegistrationEntry(
            AcademicCourseRegistration registration,
            AcademicCourse course,
            AcademicSection section,
            List<AcademicSection> alternatives) {}

    public record ChangeEntry(
            AcademicScheduleChangeRequest request,
            AcademicCourse course,
            AcademicSection from,
            AcademicSection to) {}

    public record ReviewEntry(
            AcademicScheduleChangeRequest request,
            AcademicStudent student,
            AcademicCourse course,
            AcademicSection from,
            AcademicSection to) {}
}
