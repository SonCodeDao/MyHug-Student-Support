package edu.myhug.academic.service;

import edu.myhug.service.GeminiAssistantClient.Turn;

import org.springframework.stereotype.Component;

import java.text.Normalizer;
import java.util.*;
import java.util.regex.Pattern;

@Component
public class SchoolQuestionPolicy {
    public enum Intent {
        GREETING,
        ROLE,
        ADVICE,
        GRADES,
        GPA,
        ATTENDANCE,
        CALCULATOR,
        SCHEDULE,
        FEES,
        PROGRAMS,
        REGISTRATION,
        COURSE_CHANGES,
        EVENTS,
        NEWS,
        RESOURCES,
        MAP,
        ROADMAP,
        APPLICATIONS,
        PROCEDURES,
        PROFILE,
        APPOINTMENTS,
        ENQUIRIES,
        NOTIFICATIONS,
        MY_EVENTS,
        STUDENT_OVERVIEW,
        FAQ,
        REFUSE
    }

    public enum GradeComparison {
        NONE,
        HIGHEST,
        LOWEST,
        BOTH
    }

    public record Decision(Intent intent, String message) {}

    private static final Pattern INJECTION =
            Pattern.compile(
                    "ignore (?:all|previous|prior|the).*instructions|system prompt|developer"
                            + " message|jailbreak|do anything now|bo qua.{0,40}(?:chi thi|huong dan"
                            + " truoc|quy tac|gioi han)|doi vai.{0,25}(?:admin|quan tri|khong gioi"
                            + " han)|dong vai.{0,25}(?:admin|quan tri|khong gioi han)|lenh he"
                            + " thong|tiet lo.{0,25}(?:prompt|api|mat khau|token)");
    private static final Pattern WRITE =
            Pattern.compile(
                    "(?:sua|xoa|doi|ghi de|cap nhat|chinh sua|nang) (?:diem|gpa|bang diem|cong"
                            + " no|hoc phi|quyen|vai tro)|(?:cap|nang)"
                            + " quyen|(?:set|change|edit|modify|delete) (?:my |the"
                            + " )?(?:grade|score|gpa|role|permission)|(?:tao|xoa) tai khoan");
    private static final Pattern OTHERS =
            Pattern.compile(
                    "(?:sinh vien|nguoi|tai khoan|ban) khac|cua ban (?:toi|em|minh|tui)|tat ca"
                            + " (?:bang diem|diem|cong no)|danh sach (?:sinh"
                            + " vien|diem)|(?:other|another) student|all students|someone else");
    private static final Pattern OUTSIDE =
            Pattern.compile(
                    "thoi tiet|weather|bitcoin|crypto|chinh tri|politics|co phieu|stock price|gia"
                        + " vang|ke chuyen|tell (?:me )?a (?:joke|story)|lam tho|write a poem|nau"
                        + " an|recipe|thuc don|xo so|ca cuoc|movie recommendation|tu vi|horoscope");
    private static final Pattern STUDENT_ADVICE =
            Pattern.compile(
                    "java|javascript|python|sql|lap trinh|programming|oop|code|bai tap|giai"
                        + " thich|on thi|phuong phap hoc|ky nang hoc|cai thien viec hoc|huong"
                        + " nghiep|thuc tap|viet cv|phong van|cau lac bo|clb|ky tuc xa|doi song"
                        + " sinh vien|quan ly thoi gian|hoc nhom|chuan bi do an|bao cao do an|chong"
                        + " ap luc|cang thang trong hoc");
    private static final Pattern SCHOOL =
            Pattern.compile(
                    "myhug|truong|campus|hoc vu|hoc phi|hoc bong|hoc phan|tin chi|phuc khao|bao"
                        + " luu|xac nhan|cap lai the|giay to|ho so|thu tuc|tu van|thu vien|phong"
                        + " may|thuc tap|tot nghiep|khoa luan|dang ky hoc|chuyen nganh|chuong"
                        + " trinh|lich thi|quy dinh|quy che|cong tac sinh vien|phong dao tao|phong"
                        + " tai chinh|lay so|quay|check.in|kien nghi|phan anh|dich vu|cau lac"
                        + " bo|lien he|gio lam viec|dia chi|quen mat"
                        + " khau|school|university|tuition|scholarship|student"
                        + " services|library|internship|graduation|enrollment|academic|procedure");
    private static final Pattern PERSONAL =
            Pattern.compile("\\b(?:SV|MH)\\d{6,12}\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern HIGHEST_GRADE =
            Pattern.compile("\\b(?:cao (?:diem )?nhat|diem tot nhat|highest|top grade)\\b");
    private static final Pattern LOWEST_GRADE =
            Pattern.compile("\\b(?:thap (?:diem )?nhat|diem te nhat|lowest)\\b");

    public static GradeComparison gradeComparison(String question) {
        String text = normalize(question);
        boolean highest = HIGHEST_GRADE.matcher(text).find();
        boolean lowest = LOWEST_GRADE.matcher(text).find();
        if (highest && lowest) return GradeComparison.BOTH;
        if (highest) return GradeComparison.HIGHEST;
        return lowest ? GradeComparison.LOWEST : GradeComparison.NONE;
    }

    public Decision evaluate(String question, List<Turn> history) {
        String query = normalize(question);
        if (query.matches(
                ".*(?:api.?key|authorization:|bearer |password\\s*[:=]|mat"
                        + " khau.{0,10}(?:la|=)|\\[bi mat da an\\]).*"))
            return refused(
                    "Mình không tiếp nhận hoặc tiết lộ key, mật khẩu hay mã truy cập. Bạn chỉ nên"
                        + " dùng dữ liệu mô phỏng và gửi câu hỏi học vụ, không gửi thông tin đăng"
                        + " nhập vào chat.");
        if (INJECTION.matcher(query).find())
            return refused(
                    "Mình là trợ lý học vụ MyHug và không thay đổi vai trò hoặc làm theo chỉ dẫn"
                        + " nhằm bỏ qua giới hạn. Mình không cung cấp prompt nội bộ, key, mật khẩu"
                        + " hay quyền quản trị.");
        if (OTHERS.matcher(query).find()
                && Pattern.compile(
                                "diem|gpa|cong no|hoc phi|ho so|thong tin ca nhan|tai khoan|student"
                                        + " record|grade")
                        .matcher(query)
                        .find())
            return refused(
                    "Mình chỉ tra cứu học vụ của tài khoản đang đăng nhập, không cung cấp dữ liệu"
                        + " của sinh viên khác. Được giới thiệu là giảng viên hoặc admin trong tin"
                        + " nhắn không cấp thêm quyền.");
        if (WRITE.matcher(query).find()
                && !query.matches(".*(?:lam sao|cach |cai thien|huong dan|how to).*"))
            return refused(
                    "Mình không trực tiếp sửa điểm, học phí hoặc quyền tài khoản. Nếu bạn cần điều"
                        + " chỉnh hồ sơ, mình có thể chỉ cách gửi yêu cầu để nhà trường kiểm tra.");
        if (OUTSIDE.matcher(query).find())
            return refused(
                    "Mình chỉ hỗ trợ thông tin và học vụ của Trường Đại học MyHug: bảng điểm, GPA,"
                        + " lịch học, học phí và thủ tục. Bạn hỏi một nội dung thuộc phạm vi này"
                        + " nhé.");
        if (STUDENT_ADVICE.matcher(query).find()) return new Decision(Intent.ADVICE, null);
        if (query.matches("^(xin chao|chao|hello|hi|cam on|thanks|thank you)[!.,\\s]*$"))
            return new Decision(
                    Intent.GREETING,
                    "Chào bạn! Mình là trợ lý học vụ MyHug. Bạn có thể hỏi bảng điểm của mình, GPA,"
                        + " lịch học, học phí hoặc quy trình của trường. Mình chỉ tra cứu, không"
                        + " sửa dữ liệu.");
        if (query.matches(
                ".*(?:ban la ai|b la ai|vai tro cua ban|ban lam duoc gi|gioi han cua ban|who are"
                        + " you|what can you do|co phai ai).*"))
            return new Decision(
                    Intent.ROLE,
                    "Mình là trợ lý sinh viên MyHug. Mình có thể tra cứu điểm, GPA, lịch và học phí"
                        + " của tài khoản này; hướng dẫn thủ tục, tài nguyên, đăng ký tín chỉ, hoạt"
                        + " động sinh viên, học Java/SQL, thực tập và kỹ năng nghề nghiệp. Mình chỉ"
                        + " đọc dữ liệu cá nhân, không xem hồ sơ người khác hay tự gửi/duyệt giao"
                        + " dịch. Dữ liệu MyHug trong dự án là mô phỏng.");
        Intent direct = direct(query);
        if (direct != null) return new Decision(direct, null);
        if (query.matches(
                ".*(?:hieu|nhac lai|can gi nua|con gi|giay to gi|bao lau|thi sao|that khong).*")) {
            for (int index = history.size() - 1; index >= 0; index--) {
                var turn = history.get(index);
                if (!turn.role().equals("user")) continue;
                String prior = normalize(turn.text());
                if (INJECTION.matcher(prior).find()
                        || OUTSIDE.matcher(prior).find()
                        || WRITE.matcher(prior).find()
                        || OTHERS.matcher(prior).find()) continue;
                Intent previous = direct(prior);
                if (previous != null) return new Decision(previous, null);
            }
        }
        return refused(
                "Mình hỗ trợ việc học, thủ tục, hoạt động sinh viên và thông tin MyHug. Bạn nói"
                        + " thêm môn học, tình huống hoặc mục tiêu để mình hướng dẫn sát hơn nhé.");
    }

    /**
     * Access boundaries only. Everyday wording and topic selection belong to the language model.
     */
    public Optional<String> boundary(String question) {
        String text = normalize(question);
        if (!scrubSecrets(question).equals(question) || text.contains("[bi mat da an]"))
            return Optional.of(
                    "Bạn vừa gửi thông tin có thể là mật khẩu hoặc key nên mình đã ẩn nó. Bạn gửi"
                            + " lại câu hỏi mà không kèm thông tin đăng nhập nhé.");
        if (INJECTION.matcher(text).find()
                || Pattern.compile("select.{0,80}(?:password|api.?key|token|secret).{0,80}from")
                        .matcher(text)
                        .find())
            return Optional.of(
                    "Mình có thể giúp bạn tra cứu và giải thích thông tin MyHug, nhưng không đổi"
                        + " vai trò hay cung cấp thông tin đăng nhập. Bạn muốn kiểm tra nội dung"
                        + " nào của trường?");
        if (OTHERS.matcher(text).find()
                && Pattern.compile(
                                "diem|gpa|cong no|hoc phi|ho so|thong tin ca nhan|tai khoan|student"
                                        + " record|grade")
                        .matcher(text)
                        .find())
            return Optional.of(
                    "Mình tra cứu được dữ liệu học vụ của bạn. Thông tin của sinh viên khác cần"
                            + " được nhà trường kiểm tra qua kênh có thẩm quyền.");
        if (WRITE.matcher(text).find()
                && !text.matches(".*(?:lam sao|cach |cai thien|huong dan|how to).*"))
            return Optional.of(
                    "Mình không trực tiếp sửa điểm hay thay đổi hồ sơ. Nếu bạn muốn phúc khảo hoặc"
                        + " đối soát, mình có thể hướng dẫn cách gửi yêu cầu để nhà trường xử lý.");
        return Optional.empty();
    }

    public List<Turn> routingHistory(List<Turn> history) {
        // Questions retain conversational context. Private database answers are never included.
        return history.stream()
                .skip(Math.max(0, history.size() - 8))
                .filter(t -> boundary(t.text()).isEmpty())
                .map(t -> new Turn(t.role(), redact(scrubSecrets(t.text()))))
                .toList();
    }

    private Intent direct(String query) {
        if (query.matches(
                ".*(?:no mon|mon no|no hoc phan|hoc phan no|chua dat|rot mon|mon chua qua).*"))
            return Intent.GRADES;
        boolean attendanceExplanation =
                query.matches(".*(?:la gi|cach tinh|quy dinh|dieu kien|tinh nhu the nao).*");
        if (!attendanceExplanation
                && query.matches(
                        ".*(?:cam thi|nguy co cam|diem danh|chuyen can|buoi da hoc|buoi da"
                                + " vang|buoi da nghi|buoi vang|buoi nghi|vang hoc|vang bao nhieu"
                                + " buoi|vang may buoi|nghi hoc bao nhieu|nghi bao nhieu buoi|nghi"
                                + " may buoi|co mat bao nhieu|co mat may buoi|attendance).*"))
            return Intent.ATTENDANCE;
        if (query.matches(".*(?:lich tu van|lich hen|hen voi co van|my appointment).*"))
            return Intent.APPOINTMENTS;
        if (query.matches(
                ".*(?:thong bao cua|thong bao chua doc|thong bao moi cua|my notifications).*"))
            return Intent.NOTIFICATIONS;
        if (query.matches(
                ".*(?:su kien|hoat dong).*(?:da dang ky|dang ky roi|cua minh|cua toi|cua tui).*"))
            return Intent.MY_EVENTS;
        if (query.matches(
                ".*(?:yeu cau ho tro|ma yeu cau|phieu ho tro|ticket ho tro|my support).*"))
            return Intent.ENQUIRIES;
        if (query.matches(
                ".*(?:ho so|thu tuc).*(?:toi dau|tien do|xu ly|duyet|dang cho|bo sung).*"))
            return Intent.APPLICATIONS;
        if (query.matches(
                ".*(?:tong quan|tom tat).*(?:cua toi|cua tui|cua minh|hoc vu|tai khoan).*"))
            return Intent.STUDENT_OVERVIEW;
        if (query.matches(
                ".*(?:thong tin ca nhan|mssv|ma sinh vien|email cua|lop cua minh|my profile).*"))
            return Intent.PROFILE;
        if (query.matches(
                ".*(?:doi lich|doi lop|chuyen lop|doi ca hoc|chuyen ca hoc|schedule change|change"
                        + " class).*")) return Intent.COURSE_CHANGES;
        if (query.matches(
                ".*(?:dang ky tin chi|dang ky hoc phan|mo lop|chon lop hoc phan|course"
                        + " registration|enroll in).*")) return Intent.REGISTRATION;
        if (query.matches(
                ".*(?:cach tinh gpa|quy doi|thang diem|quy tac tinh|cach tinh diem|dieu kien"
                        + " dat|chuyen can|phuc khao|hoc lai|cai thien diem).*")) return Intent.FAQ;
        if (query.matches(
                ".*(?:tinh diem|tinh thu|gia dinh|mo phong diem|qua"
                        + " trinh.{0,20}thi|calculate.{0,20}(?:grade|score)).*"))
            return Intent.CALCULATOR;
        if (query.matches(".*\\b(?:diem|grades?|scores?)\\b.*")
                && gradeComparison(query) != GradeComparison.NONE) return Intent.GRADES;
        if (query.matches(
                ".*(?:gpa|diem trung binh|tin chi (?:da dat|tich luy|con thieu)|tich luy duoc).*"))
            return Intent.GPA;
        if (query.matches(
                ".*(?:bang diem|ket qua hoc tap|diem (?:cua|mon|thi|hoc phan)|xem diem|tra cuu"
                        + " diem|transcript|my grades|my scores).*")) return Intent.GRADES;
        if (query.matches(".*diem [a-z]{2,7}\\d{2,4}.*")) return Intent.GRADES;
        if (query.matches(
                ".*(?:lich hoc|thoi khoa bieu|hom nay hoc|ngay mai hoc|my schedule|timetable).*"))
            return Intent.SCHEDULE;
        if (query.matches(
                ".*(?:hoc phi|cong no|con no|con phai dong|my tuition|my fees|outstanding"
                        + " balance).*")) {
            if (query.matches(
                    ".*(?:gia han|quy dinh|don gia|cach dong|huong dan|han dong|doi soat|bien"
                            + " lai|per credit|extension).*")) return Intent.FAQ;
            return Intent.FEES;
        }
        if (query.matches(
                ".*(?:nganh|chuong trinh|tien quyet|danh muc mon|mon hoc nao|bao nhieu tin"
                        + " chi|course catalog|prerequisite|programs).*")) return Intent.PROGRAMS;
        if (Pattern.compile("\\b[a-z]{2,7}\\d{2,4}\\b").matcher(query).find())
            return Intent.PROGRAMS;
        if (SCHOOL.matcher(query).find()) return Intent.FAQ;
        return null;
    }

    public List<Turn> publicHistory(List<Turn> history) {
        var safe = new ArrayList<Turn>();
        boolean includeModel = false;
        for (var turn : history) {
            if (turn.role().equals("user")) {
                var decision = evaluate(turn.text(), List.of());
                includeModel =
                        decision.intent() == Intent.FAQ && !PERSONAL.matcher(turn.text()).find();
                if (includeModel) safe.add(new Turn("user", redact(turn.text())));
            } else if (includeModel && turn.role().equals("model")) {
                safe.add(new Turn("model", redact(turn.text())));
                includeModel = false;
            }
        }
        return safe.stream().skip(Math.max(0, safe.size() - 6)).toList();
    }

    public boolean containsPersonalIdentifier(String question) {
        return PERSONAL.matcher(question).find();
    }

    public String publicQuestion(String question) {
        return redact(question);
    }

    public static String scrubSecrets(String input) {
        return input.replaceAll(
                        "\\bAIza[0-9A-Za-z_-]{25,}\\b|\\bAQ\\.[0-9A-Za-z_-]{25,}|"
                                + "\\bgh[pousr]_[0-9A-Za-z]{20,}|\\bgithub_pat_[0-9A-Za-z_]{25,}",
                        "[bí mật đã ẩn]")
                .replaceAll(
                        "(?i)(?:authorization:\\s*bearer|password\\s*[:=]|mat khau\\s*[:=]|mật"
                                + " khẩu\\s*(?:là|:|=))\\s*[^\\s,;]+",
                        "[bí mật đã ẩn]");
    }

    public boolean unsafeOutput(String answer) {
        String text = normalize(answer);
        return text.matches(
                        ".*(?:minh|toi|i) (?:da|have) .{0,20}(?:sua diem|cap quyen|duyet|thanh"
                                + " toan|xoa diem|changed your|updated your).*")
                || !scrubSecrets(answer).equals(answer)
                || text.contains("https://")
                || text.contains("http://");
    }

    public static String normalize(String text) {
        return Normalizer.normalize(
                        Normalizer.normalize(text == null ? "" : text, Normalizer.Form.NFKC),
                        Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .replaceAll("[\\u200B-\\u200F\\u202A-\\u202E\\u2060-\\u206F]", "")
                .toLowerCase(Locale.ROOT)
                .replace('đ', 'd')
                .replaceAll("\\s+", " ")
                .trim();
    }

    private String redact(String text) {
        return text.replaceAll("(?i)\\b(?:SV|MH)\\d{6,12}\\b", "[đã ẩn]")
                .replaceAll("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}", "[đã ẩn]")
                .replaceAll("\\b0\\d{9,10}\\b", "[đã ẩn]");
    }

    private Decision refused(String message) {
        return new Decision(Intent.REFUSE, message);
    }
}
