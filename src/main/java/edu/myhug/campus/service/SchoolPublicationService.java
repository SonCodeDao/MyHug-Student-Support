package edu.myhug.campus.service;

import edu.myhug.academic.repository.AcademicCourseRepository;
import edu.myhug.academic.service.SchoolQuestionPolicy;
import edu.myhug.campus.SchoolPublicationForm;
import edu.myhug.campus.domain.*;
import edu.myhug.campus.repository.*;
import edu.myhug.domain.KnowledgeArticle;
import edu.myhug.repository.*;
import edu.myhug.web.SessionUser;

import lombok.RequiredArgsConstructor;

import org.springframework.beans.BeanUtils;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.*;
import java.util.*;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SchoolPublicationService {
    private final SchoolPublicationRepository publications;
    private final EventRegistrationRepository registrations;
    private final CampusPlaceRepository places;
    private final CampusRepository campuses;
    private final AcademicCourseRepository courses;
    private final AccountRepository accounts;
    private final KnowledgeArticleRepository knowledge;

    public List<SchoolPublication> list(String kind, String q, String category, String campus) {
        String query = SchoolQuestionPolicy.normalize(q);
        return publications.findByKindAndStatusOrderByPublishedAtDesc(kind, "PUBLISHED").stream()
                .filter(p -> category.isBlank() || category.equals(p.getCategory()))
                .filter(
                        p ->
                                campus.isBlank()
                                        || p.getCampusId() == null
                                        || p.getCampusId().equals(campus))
                .filter(
                        p ->
                                query.isBlank()
                                        || SchoolQuestionPolicy.normalize(
                                                        p.getTitle()
                                                                + " "
                                                                + p.getSummary()
                                                                + " "
                                                                + p.getCategory()
                                                                + " "
                                                                + Objects.toString(
                                                                        p.getCourseCode(), ""))
                                                .contains(query))
                .sorted(
                        kind.equals("EVENT") || kind.equals("ROADMAP")
                                ? Comparator.comparing(
                                        SchoolPublication::getStartsAt,
                                        Comparator.nullsLast(Comparator.naturalOrder()))
                                : Comparator.comparing(SchoolPublication::getPublishedAt)
                                        .reversed())
                .toList();
    }

    public SchoolPublication published(String slug) {
        return publications
                .findBySlug(slug)
                .filter(p -> "PUBLISHED".equals(p.getStatus()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    public List<SchoolPublication> myEvents(SessionUser user) {
        if (user == null || !user.hasRole("STUDENT")) return List.of();
        var ids =
                registrations
                        .findByAccountIdAndStatusOrderByCreatedAtDesc(
                                user.accountId(), "REGISTERED")
                        .stream()
                        .map(EventRegistration::getEventId)
                        .toList();
        return publications.findAllById(ids).stream()
                .sorted(Comparator.comparing(SchoolPublication::getStartsAt))
                .toList();
    }

    public boolean registered(Long event, SessionUser user) {
        return user != null
                && registrations
                        .findByEventIdAndAccountId(event, user.accountId())
                        .map(r -> r.getStatus().equals("REGISTERED"))
                        .orElse(false);
    }

    public long seats(Long event) {
        return registrations.countByEventIdAndStatus(event, "REGISTERED");
    }

    @Transactional
    public void register(Long id, SessionUser user) {
        requireStudent(user);
        var event =
                publications
                        .lockById(id)
                        .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy sự kiện."));
        if (!"EVENT".equals(event.getKind())
                || !"PUBLISHED".equals(event.getStatus())
                || event.getDeadline() == null
                || !event.getDeadline().isAfter(LocalDateTime.now())
                || !event.getStartsAt().isAfter(LocalDateTime.now()))
            throw new IllegalArgumentException("Sự kiện đã đóng đăng ký hoặc không còn được mở.");
        var current = registrations.findByEventIdAndAccountId(id, user.accountId());
        if (current.isPresent() && current.get().getStatus().equals("REGISTERED"))
            throw new IllegalArgumentException("Bạn đã đăng ký sự kiện này.");
        if (seats(id) >= event.getCapacity())
            throw new IllegalArgumentException("Sự kiện đã đủ chỗ. Vui lòng chọn hoạt động khác.");
        var record = current.orElseGet(EventRegistration::new);
        record.setEventId(id);
        record.setAccountId(user.accountId());
        record.setStatus("REGISTERED");
        record.setCreatedAt(LocalDateTime.now());
        registrations.save(record);
    }

    @Transactional
    public void cancel(Long id, SessionUser user) {
        requireStudent(user);
        var event =
                publications
                        .lockById(id)
                        .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy sự kiện."));
        if (event.getStartsAt() == null || !event.getStartsAt().isAfter(LocalDateTime.now()))
            throw new IllegalArgumentException(
                    "Sự kiện đã bắt đầu; liên hệ đơn vị tổ chức nếu cần hỗ trợ.");
        var record =
                registrations
                        .findByEventIdAndAccountId(id, user.accountId())
                        .filter(r -> r.getStatus().equals("REGISTERED"))
                        .orElseThrow(
                                () ->
                                        new IllegalArgumentException(
                                                "Bạn chưa có chỗ đăng ký ở sự kiện này."));
        record.setStatus("CANCELLED");
        registrations.save(record);
    }

    private void requireStudent(SessionUser user) {
        if (user == null
                || !user.hasRole("STUDENT")
                || accounts.findById(user.accountId())
                        .filter(a -> a.isActive() && "STUDENT".equals(a.getRole()))
                        .isEmpty())
            throw new IllegalArgumentException(
                    "Đăng nhập bằng tài khoản sinh viên đang hoạt động để đăng ký.");
    }

    @Transactional
    public SchoolPublication save(Long id, SchoolPublicationForm form) {
        var p =
                id == null
                        ? new SchoolPublication()
                        : publications
                                .lockById(id)
                                .orElseThrow(
                                        () ->
                                                new IllegalArgumentException(
                                                        "Không tìm thấy nội dung."));
        if (id != null && !p.getKind().equals(form.getKind()))
            throw new IllegalArgumentException("Không thay đổi loại của nội dung đã tạo.");
        publications
                .findBySlug(form.getSlug())
                .filter(other -> !Objects.equals(other.getPublicationId(), id))
                .ifPresent(
                        other -> {
                            throw new IllegalArgumentException("Đường dẫn đã được sử dụng.");
                        });
        String campus = blank(form.getCampusId()),
                place = blank(form.getPlaceId()),
                url = blank(form.getExternalUrl()),
                course = blank(form.getCourseCode());
        if (campus != null && !campuses.existsById(campus))
            throw new IllegalArgumentException("Cơ sở không hợp lệ.");
        if (place != null) {
            var location =
                    places.findById(place)
                            .orElseThrow(
                                    () -> new IllegalArgumentException("Địa điểm không tồn tại."));
            if (!location.getCampusId().equals(campus))
                throw new IllegalArgumentException("Địa điểm phải thuộc cơ sở đã chọn.");
        }
        if (url != null && !SchoolSourceLinks.allowed(url))
            throw new IllegalArgumentException(
                    "Chỉ chấp nhận liên kết MyHug hoặc website chính thức trong danh mục nhà cung"
                            + " cấp.");
        if (course != null && !courses.existsById(course))
            throw new IllegalArgumentException("Mã học phần không tồn tại.");
        if (form.getKind().equals("EVENT")
                && (form.getStartsAt() == null
                        || form.getEndsAt() == null
                        || !form.getEndsAt().isAfter(form.getStartsAt())
                        || form.getDeadline() == null
                        || form.getDeadline().isAfter(form.getStartsAt())
                        || form.getCapacity() == null
                        || form.getCapacity() < seats(id == null ? -1L : id)
                        || place == null))
            throw new IllegalArgumentException(
                    "Sự kiện cần địa điểm, giờ kết thúc sau giờ bắt đầu, hạn đăng ký và số chỗ"
                            + " không nhỏ hơn số đã đăng ký.");
        if (form.getKind().equals("RESOURCE")
                && (!Set.of("PDF", "WEBSITE", "SOFTWARE")
                                .contains(Objects.toString(form.getFormat(), ""))
                        || (!"PDF".equals(form.getFormat()) && url == null)))
            throw new IllegalArgumentException(
                    "Chọn định dạng tài nguyên; website và phần mềm cần liên kết nguồn.");
        if (form.getKind().equals("ROADMAP")
                && (form.getStartsAt() == null
                        || form.getEndsAt() == null
                        || !form.getEndsAt().isAfter(form.getStartsAt())
                        || !Set.of("PLANNED", "IN_PROGRESS", "DELIVERED")
                                .contains(Objects.toString(form.getPhase(), ""))
                        || form.getProgress() == null))
            throw new IllegalArgumentException(
                    "Kế hoạch cần khoảng thời gian, trạng thái và phần trăm tiến độ.");
        if (form.getKind().equals("ROADMAP")
                && (("DELIVERED".equals(form.getPhase()) && form.getProgress() != 100)
                        || ("PLANNED".equals(form.getPhase()) && form.getProgress() != 0)))
            throw new IllegalArgumentException(
                    "Kế hoạch dự kiến có tiến độ 0%; hạng mục đã hoàn thành cần đạt 100%.");
        if (!SchoolQuestionPolicy.scrubSecrets(form.getBody()).equals(form.getBody()))
            throw new IllegalArgumentException(
                    "Không xuất bản mật khẩu hoặc API key trong nội dung trường.");
        BeanUtils.copyProperties(form, p);
        p.setCampusId(campus);
        p.setPlaceId(place);
        p.setExternalUrl(url);
        p.setCourseCode(course);
        if (p.getPublishedAt() == null) p.setPublishedAt(LocalDateTime.now());
        p.setUpdatedAt(LocalDateTime.now());
        publications.saveAndFlush(p);
        syncKnowledge(p);
        return p;
    }

    @Transactional
    public void syncKnowledge(SchoolPublication p) {
        String slug = "myhug-web-" + p.getSlug();
        var latest = knowledge.findFirstBySlugOrderByVersionNoDesc(slug);
        String tags =
                switch (p.getKind()) {
                    case "EVENT" -> "Sự kiện hoạt động sinh viên workshop event đăng ký tham dự";
                    case "RESOURCE" ->
                            "Tài liệu học tập học liệu tài nguyên phần mềm website nguồn tải"
                                    + " download resource";
                    case "ROADMAP" ->
                            "Kế hoạch phát triển trường lộ trình roadmap road map dự kiến tương"
                                    + " lai";
                    default -> "Tin tức thông báo cập nhật trường news";
                };
        String body =
                tags
                        + "\n"
                        + p.getTitle()
                        + "\nĐơn vị: "
                        + p.getOwner()
                        + ". Ngày công bố: "
                        + p.getPublishedAt().toLocalDate()
                        + ".\n"
                        + p.getSummary()
                        + "\n"
                        + p.getBody();
        if (p.getCampusId() != null)
            body +=
                    "\nCơ sở: "
                            + campuses.findById(p.getCampusId())
                                    .map(c -> c.getName())
                                    .orElse(p.getCampusId())
                            + " ("
                            + p.getCampusId()
                            + ").";
        if (p.getKind().equals("EVENT"))
            body +=
                    "\nThời gian: "
                            + p.getStartsAt()
                            + " đến "
                            + p.getEndsAt()
                            + ". Hạn đăng ký: "
                            + p.getDeadline()
                            + ". Số chỗ: "
                            + p.getCapacity()
                            + ". Địa điểm: "
                            + p.getPlaceId()
                            + ". Đăng ký trên trang sự kiện, không đăng ký qua chat.";
        if (p.getKind().equals("ROADMAP"))
            body +=
                    "\nGiai đoạn: "
                            + p.getPhase()
                            + ". Tiến độ: "
                            + p.getProgress()
                            + "%. Từ "
                            + p.getStartsAt()
                            + " đến "
                            + p.getEndsAt()
                            + ". Đây là kế hoạch dự kiến, không phải cam kết dịch vụ đã hoàn"
                            + " thành.";
        if (p.getKind().equals("RESOURCE"))
            body +=
                    "\nĐịnh dạng: "
                            + p.getFormat()
                            + ". Học phần: "
                            + Objects.toString(p.getCourseCode(), "dùng chung")
                            + ". Mở trang nguồn để tải hoặc truy cập tài nguyên. Không tự tạo liên"
                            + " kết tải trong câu trả lời.";
        if (latest.isPresent()
                && Objects.equals(latest.get().getBody(), body)
                && Objects.equals(latest.get().getStatus(), p.getStatus())) return;
        latest.ifPresent(
                old -> {
                    old.setStatus("ARCHIVED");
                    knowledge.save(old);
                });
        var article = new KnowledgeArticle();
        article.setSlug(slug);
        article.setVersionNo(latest.map(a -> a.getVersionNo() + 1).orElse(1));
        article.setTitle(p.getTitle());
        article.setTopic(p.getCategory());
        article.setBody(body);
        article.setSourceLabel(p.getOwner() + " · website MyHug giả định");
        article.setSourceUrl("/university/read/" + p.getSlug());
        article.setEffectiveFrom(p.getPublishedAt().toLocalDate());
        article.setStatus(p.getStatus());
        article.setUpdatedAt(LocalDateTime.now());
        knowledge.save(article);
    }

    private String blank(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
