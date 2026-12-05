package edu.myhug.service;

import edu.myhug.academic.service.SchoolQuestionPolicy;
import edu.myhug.campus.service.SchoolInformationReadService.Reply;
import edu.myhug.domain.*;
import edu.myhug.repository.*;
import edu.myhug.web.SessionUser;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class StudentSupportReadService {
    private final StudentApplicationRepository applications;
    private final ProcedureDefinitionRepository definitions;
    private final AccountRepository accounts;
    private static final Set<String> STOP =
            Set.of(
                    "toi", "tui", "minh", "ban", "cua", "cho", "giup", "thu", "tuc", "ho", "so",
                    "den", "dau", "roi", "the", "nao", "ket", "qua", "tai", "xuong", "pdf", "muon",
                    "can", "xin", "xem", "trang", "thai", "duoc", "chua", "dang", "lam", "nhung",
                    "giay");
    private static final Map<String, String> STATUS =
            Map.of(
                    "DRAFT",
                    "Bản nháp chưa nộp",
                    "SUBMITTED",
                    "Đã nộp, chờ tiếp nhận",
                    "REVIEWING",
                    "Đang được nhân viên phụ trách xử lý",
                    "NEEDS_INFO",
                    "Cần bạn bổ sung hồ sơ",
                    "APPROVAL_PENDING",
                    "Nhân viên đã xử lý xong, đang chờ giám sát duyệt",
                    "APPROVED",
                    "Đã được duyệt, có kết quả",
                    "REJECTED",
                    "Không được duyệt",
                    "CANCELLED",
                    "Đã hủy");

    public Reply answer(SchoolQuestionPolicy.Intent intent, SessionUser user, String query) {
        String q = SchoolQuestionPolicy.normalize(query);
        var links = new ArrayList<ChatService.Source>();
        var text = new StringBuilder();
        var allDefinitions = definitions.findAll();
        var byId = new HashMap<String, ProcedureDefinition>();
        allDefinitions.forEach(p -> byId.put(p.getProcedureId(), p));
        if (intent == SchoolQuestionPolicy.Intent.PROCEDURES) {
            var active =
                    rank(allDefinitions.stream().filter(ProcedureDefinition::isActive).toList(), q);
            text.append("**Thủ tục và nơi thực hiện**\n\n");
            for (var p : active.stream().limit(3).toList()) {
                text.append("- **")
                        .append(p.getTitle())
                        .append("** · ")
                        .append(p.getDepartment())
                        .append("\n  Hồ sơ: ")
                        .append(p.getRequirements())
                        .append("\n  Thời gian dự kiến: ")
                        .append(p.getProcessingDays())
                        .append(" ngày làm việc.\n\n");
                links.add(
                        new ChatService.Source(
                                "Mở thủ tục · " + p.getTitle(),
                                "/student/procedures?q="
                                        + URLEncoder.encode(p.getTitle(), StandardCharsets.UTF_8)));
            }
            if (active.isEmpty()) text.append("Chưa có thủ tục phù hợp đang mở tiếp nhận.\n");
            text.append("Mở thủ tục bên dưới để xem yêu cầu và tự xác nhận bắt đầu hồ sơ.");
            links.add(new ChatService.Source("Tất cả thủ tục trực tuyến", "/student/procedures"));
            return new Reply(text.toString(), List.of(), links);
        }
        if (user == null || !user.hasRole("STUDENT"))
            return new Reply(
                    "Bạn cần đăng nhập bằng tài khoản sinh viên để xem tiến độ và kết quả hồ sơ của"
                            + " mình.",
                    List.of());
        // The student ID is exclusively from the authenticated session, never from query/model
        // output.
        var mine =
                applications.findByStudentIdOrderByUpdatedAtDesc(user.accountId()).stream()
                        .filter(a -> a.getStudentId().equals(user.accountId()))
                        .toList();
        var reference = Pattern.compile("\\b(?:hs|mh)-[a-z0-9-]{3,}\\b").matcher(q);
        if (reference.find()) {
            String ref = reference.group();
            mine = mine.stream().filter(a -> a.getReference().equalsIgnoreCase(ref)).toList();
        } else {
            var matching = rank(allDefinitions, q);
            var ids = matching.stream().map(ProcedureDefinition::getProcedureId).toList();
            if (matching.size() < allDefinitions.size())
                mine = mine.stream().filter(a -> ids.contains(a.getProcedureId())).toList();
        }
        boolean downloading =
                q.matches(".*(?:tai xuong|tai pdf|tai (?:ket qua|giay)|ket qua da duyet).*");
        if (downloading)
            mine = mine.stream().filter(a -> "APPROVED".equals(a.getStatus())).toList();
        if (mine.isEmpty()) {
            text.append(
                    downloading
                            ? "Bạn chưa có kết quả phù hợp đã được duyệt để tải. Mình không tạo nút"
                                    + " tải cho hồ sơ chưa được duyệt."
                            : "Chưa tìm thấy hồ sơ phù hợp trong tài khoản của bạn. Bạn có thể mở"
                                  + " danh sách hoặc cho mình mã hồ sơ để kiểm tra chính xác hơn.");
            links.add(new ChatService.Source("Hồ sơ của tôi", "/student/applications"));
            return new Reply(text.toString(), List.of(), links);
        }
        var priority =
                Map.of(
                        "NEEDS_INFO",
                        0,
                        "REVIEWING",
                        1,
                        "APPROVAL_PENDING",
                        2,
                        "SUBMITTED",
                        3,
                        "APPROVED",
                        4,
                        "DRAFT",
                        5,
                        "REJECTED",
                        6,
                        "CANCELLED",
                        7);
        mine =
                mine.stream()
                        .sorted(
                                Comparator.comparingInt(
                                        a -> priority.getOrDefault(a.getStatus(), 7)))
                        .toList();
        text.append("**Tiến độ hồ sơ của bạn**\n\n");
        if (mine.size() > 3)
            text.append("Có ")
                    .append(mine.size())
                    .append(
                            " hồ sơ phù hợp. Dưới đây là các hồ sơ cần chú ý trước; mở danh sách để"
                                    + " xem tất cả.\n\n");
        for (var a : mine.stream().limit(3).toList()) {
            var definition = byId.get(a.getProcedureId());
            String title = definition == null ? a.getProcedureId() : definition.getTitle();
            text.append("- **")
                    .append(a.getReference())
                    .append(" · ")
                    .append(title)
                    .append("**\n  ")
                    .append(STATUS.getOrDefault(a.getStatus(), a.getStatus()));
            if (a.getUpdatedAt() != null)
                text.append(" · Cập nhật ")
                        .append(
                                a.getUpdatedAt()
                                        .format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")));
            if (q.matches(".*(?:ai |phu trach|tiep nhan|nguoi duyet|phan cong).*")) {
                String assignee =
                        a.getAssigneeId() == null
                                ? "Chưa phân công"
                                : accounts.findById(a.getAssigneeId())
                                        .map(Account::getFullName)
                                        .orElse("Chưa có thông tin");
                text.append("\n  Nhân viên phụ trách: ").append(assignee);
                if (a.getDecisionById() != null)
                    accounts.findById(a.getDecisionById())
                            .map(Account::getFullName)
                            .ifPresent(name -> text.append(" · Người đã duyệt: ").append(name));
            }
            if (a.getResultNote() != null && !a.getResultNote().isBlank())
                text.append("\n  Phản hồi: ")
                        .append(
                                a.getResultNote()
                                        .substring(0, Math.min(500, a.getResultNote().length())));
            if (a.getDueAt() != null
                    && Set.of("SUBMITTED", "REVIEWING", "NEEDS_INFO", "APPROVAL_PENDING")
                            .contains(a.getStatus()))
                text.append("\n  Mốc xử lý dự kiến: ")
                        .append(a.getDueAt().format(DateTimeFormatter.ofPattern("dd/MM/yyyy")));
            text.append("\n\n");
            String base = "/student/applications/" + a.getApplicationId();
            links.add(
                    new ChatService.Source(
                            (Set.of("DRAFT", "NEEDS_INFO").contains(a.getStatus())
                                            ? "Mở / bổ sung · "
                                            : "Xem tiến độ · ")
                                    + a.getReference(),
                            base));
            if ("APPROVED".equals(a.getStatus()))
                links.add(
                        new ChatService.Source(
                                "Tải kết quả PDF · " + a.getReference(), base + "/result.pdf"));
        }
        links.add(new ChatService.Source("Tất cả hồ sơ của tôi", "/student/applications"));
        return new Reply(text.toString().trim(), List.of(), links);
    }

    private List<ProcedureDefinition> rank(List<ProcedureDefinition> items, String query) {
        var words =
                Arrays.stream(query.split("[^a-z0-9]+"))
                        .filter(w -> w.length() > 2 && !STOP.contains(w))
                        .distinct()
                        .toList();
        var ranked =
                items.stream()
                        .map(
                                p -> {
                                    String title =
                                            SchoolQuestionPolicy.normalize(
                                                    p.getTitle() + " " + p.getCategory());
                                    return Map.entry(
                                            p,
                                            (int) words.stream().filter(title::contains).count());
                                })
                        .sorted(
                                Map.Entry.<ProcedureDefinition, Integer>comparingByValue()
                                        .reversed())
                        .toList();
        int best = ranked.isEmpty() ? 0 : ranked.get(0).getValue();
        return ranked.stream()
                .filter(e -> best == 0 || e.getValue() == best)
                .map(Map.Entry::getKey)
                .toList();
    }
}
