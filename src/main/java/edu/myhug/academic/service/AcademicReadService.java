package edu.myhug.academic.service;

import edu.myhug.academic.domain.*;
import edu.myhug.academic.repository.*;
import edu.myhug.repository.AccountRepository;
import edu.myhug.web.SessionUser;

import lombok.RequiredArgsConstructor;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** Only fixed, account-scoped repository reads. No method accepts another account/student ID. */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class AcademicReadService {
    private final AcademicStudentRepository students;
    private final AcademicCourseRepository courses;
    private final AcademicTermRepository terms;
    private final AcademicProgramRepository programs;
    private final AcademicEnrollmentRepository enrollments;
    private final AcademicSessionRepository sessions;
    private final StudentChargeRepository charges;
    private final AccountRepository accounts;
    private final GradeCalculator calculator;
    private final SchoolCatalog catalog;
    private final edu.myhug.campus.service.SchoolDirectoryService directory;

    public AcademicStudent profile(SessionUser user) {
        if (user == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        var account =
                accounts.findById(user.accountId())
                        .filter(a -> a.isActive() && a.getRole().equals("STUDENT"))
                        .orElseThrow(
                                () ->
                                        new ResponseStatusException(
                                                HttpStatus.FORBIDDEN,
                                                "Chỉ tài khoản sinh viên được tra cứu học vụ cá"
                                                        + " nhân."));
        return students.findByAccountId(account.getAccountId())
                .orElseThrow(
                        () ->
                                new IllegalArgumentException(
                                        "Tài khoản chưa có hồ sơ học vụ. Hãy liên hệ Phòng Đào"
                                                + " tạo."));
    }

    public Snapshot snapshot(SessionUser user, String selectedTerm) {
        var student = profile(user);
        var courseMap =
                courses.findAll().stream()
                        .collect(
                                Collectors.toMap(
                                        AcademicCourse::getCourseCode, Function.identity()));
        var termList = terms.findAllByOrderByStartsOnDesc();
        var termMap =
                termList.stream()
                        .collect(Collectors.toMap(AcademicTerm::getTermId, Function.identity()));
        var termLabels = new HashMap<String, String>();
        for (int index = 0; index < termList.size(); index++)
            termLabels.put(termList.get(index).getTermId(), "Kỳ " + (termList.size() - index));
        if (selectedTerm != null && !selectedTerm.isBlank() && !termMap.containsKey(selectedTerm))
            throw new IllegalArgumentException("Học kỳ không tồn tại.");
        var all =
                enrollments.findByStudentCodeOrderByTermIdDescCourseCodeAscAttemptDesc(
                        student.getStudentCode());
        var rows =
                all.stream()
                        .filter(
                                e ->
                                        selectedTerm == null
                                                || selectedTerm.isBlank()
                                                || e.getTermId().equals(selectedTerm))
                        .sorted(
                                Comparator.comparing(
                                                (AcademicEnrollment e) ->
                                                        termMap.get(e.getTermId()).getStartsOn())
                                        .reversed()
                                        .thenComparing(AcademicEnrollment::getCourseCode)
                                        .thenComparing(
                                                Comparator.comparingInt(
                                                                AcademicEnrollment::getAttempt)
                                                        .reversed()))
                        .map(
                                e ->
                                        new GradeRow(
                                                e,
                                                courseMap.get(e.getCourseCode()),
                                                termLabels.getOrDefault(
                                                        e.getTermId(),
                                                        termMap.get(e.getTermId()).getName()),
                                                e.getStatus().equals("COMPLETED")
                                                        ? calculator.calculate(
                                                                e.getCourseworkScore(),
                                                                e.getExamScore(),
                                                                e.getAttendance(),
                                                                courseMap.get(e.getCourseCode()))
                                                        : null))
                        .toList();
        var ledger = charges.findByStudentCodeOrderByDueOnDesc(student.getStudentCode());
        BigDecimal balance =
                ledger.stream()
                        .map(c -> c.getAmount().subtract(c.getPaidAmount()))
                        .reduce(BigDecimal.ZERO, BigDecimal::add);
        var timetable =
                sessions
                        .findByClassNameAndCampusIdAndStartsAtBetweenOrderByStartsAtAsc(
                                student.getClassName(),
                                student.getCampusId(),
                                LocalDate.now().atStartOfDay(),
                                LocalDate.now().plusDays(30).atTime(23, 59))
                        .stream()
                        .filter(session -> !"CANCELLED".equals(session.getStatus()))
                        .toList();
        return new Snapshot(
                student,
                programs.findById(student.getProgramId()).orElseThrow(),
                termList,
                rows,
                calculator.summarize(all, courseMap),
                ledger,
                balance,
                timetable,
                courseMap,
                courses.findByProgramIdOrProgramIdIsNullOrderByCourseCodeAsc(
                        student.getProgramId()));
    }

    public AcademicCourse ownCourse(SessionUser user, String code) {
        var student = profile(user);
        return courses.findById(code)
                .filter(
                        c ->
                                c.getProgramId() == null
                                        || c.getProgramId().equals(student.getProgramId()))
                .orElseThrow(
                        () ->
                                new IllegalArgumentException(
                                        "Chọn học phần trong chương trình của bạn."));
    }

    public String answer(SchoolQuestionPolicy.Intent intent, SessionUser user, String question) {
        var student = profile(user);
        var identifiers = Pattern.compile("(?i)\\b(?:SV|MH)\\d{6,12}\\b").matcher(question);
        while (identifiers.find())
            if (!identifiers.group().equalsIgnoreCase(student.getStudentCode()))
                return "Mình chỉ được tra cứu học vụ của tài khoản đang đăng nhập. Không thể cung"
                        + " cấp bảng điểm, lịch học hoặc công nợ của sinh viên khác.";
        if (intent == SchoolQuestionPolicy.Intent.CALCULATOR) return simulate(user, question);
        String term = requestedTerm(question);
        if (term.equals("MISSING"))
            return "Dữ liệu MyHug hiện chỉ có Xuân, Hè và Thu 2026. Bạn chọn một trong các kỳ này;"
                    + " mình không tạo điểm cho kỳ chưa có dữ liệu.";
        var data = snapshot(user, term);
        String identity = student.getFullName() + " · " + student.getStudentCode();
        if (intent == SchoolQuestionPolicy.Intent.ATTENDANCE)
            return attendanceAnswer(data, identity, question);
        if (intent == SchoolQuestionPolicy.Intent.GPA) {
            var s =
                    term.isBlank()
                            ? data.summary()
                            : calculator.summarize(
                                    data.grades().stream().map(GradeRow::enrollment).toList(),
                                    data.courseMap());
            return "**GPA "
                    + (term.isBlank() ? "tích lũy" : term)
                    + " của "
                    + identity
                    + "**\n\n"
                    + (s.gpa4() == null
                            ? "Chưa có học phần hoàn tất để tính GPA."
                            : "GPA hệ 4: **" + s.gpa4() + "/4** · Hệ 10: **" + s.gpa10() + "/10**.")
                    + "\n- Tín chỉ đã đạt: "
                    + s.earnedCredits()
                    + "/"
                    + data.program().getGraduationCredits()
                    + ".\n- Tín chỉ đang học: "
                    + s.pendingCredits()
                    + ".\n- Học phần chưa đạt sau khi đối chiếu các lượt: "
                    + s.failedCourses()
                    + "."
                    + "\n\nGPA dùng kết quả đã hoàn tất và lượt đạt tốt nhất của từng học phần.";
        }
        if (intent == SchoolQuestionPolicy.Intent.GRADES) {
            String code = courseCode(question);
            var rows =
                    data.grades().stream()
                            .filter(r -> code == null || r.course().getCourseCode().equals(code))
                            .toList();
            String normalized = SchoolQuestionPolicy.normalize(question);
            boolean debtQuery =
                    normalized.matches(
                            ".*(?:no mon|mon no|no hoc phan|hoc phan no|chua dat|rot mon|mon chua"
                                    + " qua).*");
            if (debtQuery) {
                var latest = new LinkedHashMap<String, GradeRow>();
                rows.forEach(row -> latest.putIfAbsent(row.course().getCourseCode(), row));
                var failed =
                        latest.values().stream()
                                .filter(row -> row.result() != null && !row.result().passed())
                                .toList();
                if (failed.isEmpty())
                    return "Không có học phần chưa đạt trong bảng điểm hiện tại của **"
                            + identity
                            + "**.";
                var text = new StringBuilder("**Học phần chưa đạt (" + failed.size() + ")**\n\n");
                failed.forEach(
                        row ->
                                text.append("- **")
                                        .append(row.course().getCourseCode())
                                        .append(" · ")
                                        .append(row.course().getName())
                                        .append("** · ")
                                        .append(row.termName())
                                        .append(" · ")
                                        .append(row.result().total())
                                        .append("/10 · ")
                                        .append(row.result().reason())
                                        .append(".\n"));
                return text.toString();
            }
            var comparison = SchoolQuestionPolicy.gradeComparison(question);
            if (comparison != SchoolQuestionPolicy.GradeComparison.NONE) {
                return compareGrades(rows, comparison);
            }
            if (rows.isEmpty())
                return "Không có kết quả học phần đó trong bảng điểm của "
                        + identity
                        + ". Mình không suy đoán điểm chưa được ghi nhận.";
            var text = new StringBuilder("**Bảng điểm của " + identity + "**\n\n");
            int limit =
                    SchoolQuestionPolicy.normalize(question)
                                    .matches(".*(?:tat ca|toan bo|full|all grades).*")
                            ? 30
                            : 6;
            rows.stream()
                    .limit(limit)
                    .forEach(
                            row ->
                                    text.append("- ")
                                            .append(row.course().getCourseCode())
                                            .append(" · ")
                                            .append(row.course().getName())
                                            .append(" · ")
                                            .append(row.termName())
                                            .append(" · lần ")
                                            .append(row.enrollment().getAttempt())
                                            .append(": ")
                                            .append(
                                                    row.result() == null
                                                            ? row.enrollment()
                                                                            .getStatus()
                                                                            .equals("WITHDRAWN")
                                                                    ? "Đã rút, không tính GPA"
                                                                    : "Đang học, chưa có điểm tổng"
                                                                            + " kết"
                                                            : row.result().total()
                                                                    + "/10 · "
                                                                    + row.result().letter()
                                                                    + " · "
                                                                    + row.result().reason())
                                            .append(".\n"));
            text.append("\nGPA tích lũy: ")
                    .append(
                            data.summary().gpa4() == null
                                    ? "chưa có"
                                    : data.summary().gpa4() + "/4")
                    .append(".");
            if (rows.size() > limit)
                text.append(" Đang hiển thị ")
                        .append(limit)
                        .append("/")
                        .append(rows.size())
                        .append(" kết quả; toàn bộ bảng điểm nằm trong mục Học vụ.");
            return text.toString();
        }
        if (intent == SchoolQuestionPolicy.Intent.FEES) {
            var text = new StringBuilder("**Học phí của " + identity + "**\n\n");
            var ledger =
                    data.charges().stream()
                            .filter(c -> term.isBlank() || c.getTermId().equals(term))
                            .toList();
            ledger.forEach(
                    c ->
                            text.append("- ")
                                    .append(c.getTermId())
                                    .append(": phải thu ")
                                    .append(money(c.getAmount()))
                                    .append(", đã ghi nhận ")
                                    .append(money(c.getPaidAmount()))
                                    .append(", còn ")
                                    .append(money(c.getAmount().subtract(c.getPaidAmount())))
                                    .append("; hạn ")
                                    .append(
                                            c.getDueOn()
                                                    .format(
                                                            DateTimeFormatter.ofPattern(
                                                                    "dd/MM/yyyy")))
                                    .append(".\n"));
            var balance =
                    ledger.stream()
                            .map(c -> c.getAmount().subtract(c.getPaidAmount()))
                            .reduce(BigDecimal.ZERO, BigDecimal::add);
            return text
                    + "\nTổng còn phải đóng "
                    + (term.isBlank() ? "tất cả kỳ" : "kỳ " + term)
                    + ": **"
                    + money(balance)
                    + "**. Đơn giá: "
                    + money(catalog.tuitionPerCredit())
                    + "/tín chỉ.";
        }
        if (intent == SchoolQuestionPolicy.Intent.SCHEDULE) {
            String normalized = SchoolQuestionPolicy.normalize(question);
            LocalDate date =
                    normalized.contains("hom nay")
                            ? LocalDate.now()
                            : normalized.contains("ngay mai") ? LocalDate.now().plusDays(1) : null;
            boolean nextWeek =
                    normalized.contains("tuan toi")
                            || normalized.contains("tuan sau")
                            || normalized.contains("next week");
            boolean thisWeek = normalized.contains("tuan nay") || normalized.contains("this week");
            LocalDate monday =
                    LocalDate.now()
                            .with(
                                    java.time.temporal.TemporalAdjusters.previousOrSame(
                                            DayOfWeek.MONDAY))
                            .plusWeeks(nextWeek ? 1 : 0);
            boolean nextSession =
                    normalized.matches(
                                    ".*(?:tiep theo|ke tiep|gan nhat|sap toi|next class|next"
                                            + " session).*")
                            && !nextWeek;
            var entries =
                    data.sessions().stream()
                            .filter(s -> !s.getStartsAt().isBefore(LocalDateTime.now()))
                            .filter(s -> date == null || s.getStartsAt().toLocalDate().equals(date))
                            .filter(
                                    s ->
                                            !(nextWeek || thisWeek)
                                                    || (!s.getStartsAt()
                                                                    .toLocalDate()
                                                                    .isBefore(monday)
                                                            && s.getStartsAt()
                                                                    .toLocalDate()
                                                                    .isBefore(monday.plusDays(7))))
                            .toList();
            if (entries.isEmpty())
                return "Trong lịch hiện có, "
                        + identity
                        + " chưa có buổi học "
                        + (date == null
                                ? "trong khoảng bạn hỏi"
                                : "ngày " + date.format(DateTimeFormatter.ofPattern("dd/MM/yyyy")))
                        + ". Bạn có thể kiểm tra thêm thông báo của Phòng Đào tạo.";
            var text =
                    new StringBuilder(
                            "**Lịch học của "
                                    + identity
                                    + " · lớp "
                                    + student.getClassName()
                                    + "**\n\n");
            var roomInfo = directory.roomViews(student.getCampusId());
            entries.stream()
                    .limit(nextSession ? 1 : 6)
                    .forEach(
                            s ->
                                    text.append("- ")
                                            .append(
                                                    s.getStartsAt()
                                                            .format(
                                                                    DateTimeFormatter.ofPattern(
                                                                            "dd/MM HH:mm")))
                                            .append("–")
                                            .append(
                                                    s.getEndsAt()
                                                            .format(
                                                                    DateTimeFormatter.ofPattern(
                                                                            "HH:mm")))
                                            .append(" · ")
                                            .append(
                                                    data.courseMap()
                                                            .get(s.getCourseCode())
                                                            .getName())
                                            .append(" · ")
                                            .append(
                                                    roomInfo.containsKey(s.getRoom())
                                                            ? roomInfo.get(s.getRoom()).label()
                                                            : "Phòng " + s.getRoom())
                                            .append(" · ")
                                            .append(s.getLecturer())
                                            .append(".\n"));
            return text
                    + (nextSession
                            ? "\nĐây là buổi học tiếp theo trong lịch của bạn."
                            : "\nMở Học vụ để xem đầy đủ lịch học của lớp.");
        }
        String code = courseCode(question);
        if (code != null && !data.courseMap().containsKey(code))
            return "Mình chưa tìm thấy học phần "
                    + code
                    + " trong danh mục MyHug. Bạn kiểm tra lại mã hoặc hỏi Phòng Đào tạo; mình"
                    + " không tự tạo thông tin học phần.";
        if (code != null && data.courseMap().containsKey(code)) {
            var c = data.courseMap().get(code);
            return "**"
                    + c.getCourseCode()
                    + " · "
                    + c.getName()
                    + "**\n\n- "
                    + c.getCredits()
                    + " tín chỉ.\n- Trọng số quá trình: "
                    + c.getCourseworkWeight()
                            .multiply(new BigDecimal("100"))
                            .stripTrailingZeros()
                            .toPlainString()
                    + "%; thi: "
                    + c.getExamWeight()
                            .multiply(new BigDecimal("100"))
                            .stripTrailingZeros()
                            .toPlainString()
                    + "%.\n- Tiên quyết: "
                    + (c.getPrerequisiteCode() == null ? "không có" : c.getPrerequisiteCode())
                    + ".\n\n"
                    + c.getDescription();
        }
        return "**Chương trình MyHug**\n\n"
                + programs.findAllByOrderByNameAsc().stream()
                        .map(
                                p ->
                                        "- "
                                                + p.getProgramId()
                                                + " · "
                                                + p.getName()
                                                + " · "
                                                + p.getGraduationCredits()
                                                + " tín chỉ.")
                        .collect(Collectors.joining("\n"))
                + "\n\nBạn đang thuộc ngành "
                + data.program().getName()
                + ". Xem danh mục để tra cứu mã và tiên quyết; AI không đăng ký học phần.";
    }

    public AttendanceSummary attendanceSummary(Snapshot data) {
        var current =
                data.grades().stream()
                        .filter(row -> "IN_PROGRESS".equals(row.enrollment().getStatus()))
                        .toList();
        return new AttendanceSummary(
                current.size(),
                current.stream().mapToInt(row -> row.enrollment().getSessionsHeld()).sum(),
                current.stream().mapToInt(row -> row.enrollment().getSessionsAttended()).sum(),
                current.stream().mapToInt(row -> row.enrollment().getSessionsAbsent()).sum(),
                current);
    }

    private String attendanceAnswer(Snapshot data, String identity, String question) {
        var current =
                data.grades().stream()
                        .filter(row -> "IN_PROGRESS".equals(row.enrollment().getStatus()))
                        .toList();
        if (current.isEmpty())
            return "Hiện chưa có học phần đang học nào có dữ liệu điểm danh trong kỳ bạn hỏi.";
        String normalized = SchoolQuestionPolicy.normalize(question);
        boolean askingRisk = normalized.matches(".*(?:cam thi|nguy co|sap bi cam|sap cam).*");
        var attention = current.stream().filter(GradeRow::attendanceAtRisk).toList();
        if (askingRisk && attention.isEmpty()) {
            return "**Chưa có môn nào đang học dưới ngưỡng cảnh báo cấm thi**\n\n"
                    + "Mình đã đối chiếu điểm danh của "
                    + identity
                    + ". Ngưỡng cảnh báo mô phỏng là dưới 80%.\n\n"
                    + current.stream().map(this::attendanceLine).collect(Collectors.joining("\n"));
        }
        var shown = askingRisk ? attention : current;
        String heading =
                askingRisk
                        ? "**Môn đang có nguy cơ cấm thi**"
                        : "**Điểm danh các môn đang học của " + identity + "**";
        return heading
                + "\n\n"
                + shown.stream().map(this::attendanceLine).collect(Collectors.joining("\n"))
                + "\n\n"
                + "Số buổi được tính theo dữ liệu mô phỏng của từng học phần. Ngưỡng cảnh báo là"
                + " chuyên cần dưới 80%.";
    }

    private String attendanceLine(GradeRow row) {
        var enrollment = row.enrollment();
        return "- **"
                + row.course().getCourseCode()
                + " · "
                + row.course().getName()
                + "** ("
                + row.termName()
                + "): "
                + enrollment.getSessionsHeld()
                + " buổi đã diễn ra · "
                + enrollment.getSessionsAttended()
                + " có mặt · "
                + enrollment.getSessionsAbsent()
                + " vắng · **"
                + enrollment.getAttendance().stripTrailingZeros().toPlainString()
                + "%**"
                + (row.attendanceAtRisk() ? " · **Nguy cơ cấm thi**" : "");
    }

    private String compareGrades(
            List<GradeRow> rows, SchoolQuestionPolicy.GradeComparison comparison) {
        var latest = new LinkedHashMap<String, GradeRow>();
        for (var row : rows) {
            if (row.result() != null) latest.putIfAbsent(row.course().getCourseCode(), row);
        }
        if (latest.isEmpty())
            return "Trong phạm vi bạn hỏi, chưa có môn nào có điểm tổng kết để so sánh.";

        var ranked =
                latest.values().stream()
                        .sorted(Comparator.comparing(row -> row.result().total()))
                        .toList();
        var answer = new StringJoiner("\n\n");
        if (comparison != SchoolQuestionPolicy.GradeComparison.LOWEST) {
            answer.add(
                    gradeExtreme(
                            ranked, ranked.get(ranked.size() - 1).result().total(), "cao nhất"));
        }
        if (comparison != SchoolQuestionPolicy.GradeComparison.HIGHEST) {
            answer.add(gradeExtreme(ranked, ranked.get(0).result().total(), "thấp nhất"));
        }
        return answer + "\n\nMình dùng điểm tổng kết gần nhất của mỗi môn trong phạm vi bạn hỏi.";
    }

    private String gradeExtreme(List<GradeRow> rows, BigDecimal total, String label) {
        var tied = rows.stream().filter(row -> row.result().total().compareTo(total) == 0).toList();
        String heading =
                "**Điểm " + label + ": " + total.stripTrailingZeros().toPlainString() + "/10**";
        String subjects =
                tied.stream()
                        .map(
                                row ->
                                        "**"
                                                + row.course().getName()
                                                + "** ("
                                                + row.course().getCourseCode()
                                                + ", "
                                                + row.termName()
                                                + ")")
                        .collect(Collectors.joining("\n- ", "- ", ""));
        return heading + "\n\n" + subjects;
    }

    private String simulate(SessionUser user, String question) {
        String code = courseCode(question);
        if (code == null)
            return "Bạn mở Học vụ → Tính điểm hoặc nêu rõ mã học phần và điểm, ví dụ: Tính điểm"
                    + " JAV203, quá trình 8, thi 7, chuyên cần 90%. Trọng số được lấy từ danh"
                    + " mục học phần, không tự đặt theo tin nhắn.";
        var course = ownCourse(user, code);
        String query = SchoolQuestionPolicy.normalize(question);
        BigDecimal coursework = number(query, "(?:qua trinh|qt|coursework)"),
                exam = number(query, "(?:diem thi|thi|exam)"),
                attendance = number(query, "(?:chuyen can|attendance)");
        if (coursework == null || exam == null)
            return "Để tính "
                    + code
                    + ", bạn cung cấp cả điểm quá trình và điểm thi, hoặc dùng bộ tính trong Học"
                    + " vụ. Mình không lấy điểm bạn nhập để sửa bảng điểm.";
        try {
            var result =
                    calculator.calculate(
                            coursework,
                            exam,
                            attendance == null ? new BigDecimal("100") : attendance,
                            course);
            return "**Mô phỏng "
                    + code
                    + " – không ghi vào bảng điểm**\n\n"
                    + coursework
                    + " × "
                    + course.getCourseworkWeight()
                    + " + "
                    + exam
                    + " × "
                    + course.getExamWeight()
                    + " = **"
                    + result.total()
                    + "/10**.\nĐiểm chữ: "
                    + result.letter()
                    + " · Hệ 4: "
                    + result.points()
                    + ". "
                    + result.reason()
                    + ".\n\n"
                    + (attendance == null
                            ? "Bạn chưa nêu chuyên cần; kết quả trên giả định chuyên cần 100%. Điều"
                                    + " kiện thực tế cần từ 80%."
                            : "Chuyên cần giả định: " + attendance + "%.")
                    + " Kết quả này chỉ tính tham khảo, không thay đổi điểm hoặc GPA đã lưu.";
        } catch (IllegalArgumentException invalid) {
            return invalid.getMessage() + " Vui lòng kiểm tra rồi tính lại trong Học vụ.";
        }
    }

    private BigDecimal number(String input, String label) {
        var match =
                Pattern.compile("\\b" + label + "\\s*(?:=|:|la)?\\s*(-?\\d+(?:[.,]\\d+)?)")
                        .matcher(input);
        return match.find() ? new BigDecimal(match.group(1).replace(',', '.')) : null;
    }

    private String courseCode(String input) {
        var match =
                Pattern.compile("\\b[A-Z]{2,7}\\d{2,4}\\b").matcher(input.toUpperCase(Locale.ROOT));
        return match.find() ? match.group() : null;
    }

    private String requestedTerm(String question) {
        String text = SchoolQuestionPolicy.normalize(question);
        var year = Pattern.compile("\\b20\\d{2}\\b").matcher(text);
        if (year.find() && !year.group().equals("2026")) return "MISSING";
        if (text.contains("ky nay") || text.contains("hien tai") || text.contains("current term"))
            return catalog.currentTerm();
        if (text.contains("xuan") || text.contains("spring")) return "2026-SPRING";
        if (text.contains("mua he")
                || text.contains("he 2026")
                || text.contains("ky he")
                || text.contains("summer")) return "2026-SUMMER";
        if (text.contains("thu 2026") || text.contains("ky thu") || text.contains("fall"))
            return "2026-FALL";
        return "";
    }

    public static String money(BigDecimal value) {
        return String.format(Locale.forLanguageTag("vi-VN"), "%,.0f", value) + " đ";
    }

    public record AttendanceSummary(
            int courseCount,
            int sessionsHeld,
            int sessionsAttended,
            int sessionsAbsent,
            List<GradeRow> courses) {}

    public record GradeRow(
            AcademicEnrollment enrollment,
            AcademicCourse course,
            String termName,
            GradeCalculator.Result result) {
        private static final BigDecimal ATTENDANCE_MINIMUM = new BigDecimal("80");

        public boolean attendanceAtRisk() {
            return "IN_PROGRESS".equals(enrollment.getStatus())
                    && enrollment.getAttendance() != null
                    && enrollment.getAttendance().compareTo(ATTENDANCE_MINIMUM) < 0;
        }

        public String statusLabel() {
            if ("IN_PROGRESS".equals(enrollment.getStatus())) return "Đang học";
            if ("WITHDRAWN".equals(enrollment.getStatus())) return "Đã rút";
            if (result != null
                    && enrollment.getAttendance() != null
                    && enrollment.getAttendance().compareTo(ATTENDANCE_MINIMUM) < 0)
                return "Cấm thi";
            if (result == null) return "Chưa có kết quả";
            return result.passed() ? "Đạt học phần" : "Không đạt";
        }

        public String statusClass() {
            if ("IN_PROGRESS".equals(enrollment.getStatus())) return "academic-status-progress";
            if ("WITHDRAWN".equals(enrollment.getStatus())) return "academic-status-withdrawn";
            return result != null
                            && result.passed()
                            && enrollment.getAttendance() != null
                            && enrollment.getAttendance().compareTo(ATTENDANCE_MINIMUM) >= 0
                    ? "academic-status-passed"
                    : "academic-status-failed";
        }
    }

    public record Snapshot(
            AcademicStudent student,
            AcademicProgram program,
            List<AcademicTerm> terms,
            List<GradeRow> grades,
            GradeCalculator.Summary summary,
            List<StudentCharge> charges,
            BigDecimal balance,
            List<AcademicSession> sessions,
            Map<String, AcademicCourse> courseMap,
            List<AcademicCourse> ownCourses) {}
}
