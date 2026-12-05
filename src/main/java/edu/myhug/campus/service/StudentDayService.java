package edu.myhug.campus.service;

import edu.myhug.academic.domain.AcademicCourse;
import edu.myhug.academic.domain.AcademicSession;
import edu.myhug.academic.service.AcademicReadService;
import edu.myhug.campus.domain.SchoolPublication;
import edu.myhug.domain.StudentApplication;
import edu.myhug.domain.SupportCase;
import edu.myhug.repository.SupportCaseRepository;
import edu.myhug.web.SessionUser;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class StudentDayService {
    private static final List<String> VISIBLE_CASE_STATUSES =
            List.of("OPEN", "IN_PROGRESS", "WAITING_STUDENT", "APPROVAL_PENDING", "RESOLVED");

    private final AcademicReadService academics;
    private final SchoolDirectoryService directory;
    private final SchoolPublicationService publications;
    private final SupportCaseRepository supportCases;

    public Day load(SessionUser user, List<StudentApplication> applications) {
        var academic = academics.snapshot(user, "");
        var tasks = new ArrayList<Task>();

        applications.stream()
                .filter(item -> Set.of("DRAFT", "NEEDS_INFO").contains(item.getStatus()))
                .sorted(
                        Comparator.comparingInt(
                                item -> item.getStatus().equals("NEEDS_INFO") ? 0 : 1))
                .forEach(
                        item ->
                                tasks.add(
                                        new Task(
                                                item.getStatus().equals("NEEDS_INFO")
                                                        ? "Bổ sung hồ sơ " + item.getReference()
                                                        : "Hoàn tất bản nháp "
                                                                + item.getReference(),
                                                item.getStatus().equals("NEEDS_INFO")
                                                        ? Objects.toString(
                                                                item.getResultNote(),
                                                                "Kiểm tra yêu cầu từ nhân viên.")
                                                        : "Bản nháp chưa được gửi cho nhà trường.",
                                                "/student/applications/"
                                                        + item.getApplicationId())));

        academic.charges().stream()
                .filter(charge -> charge.getAmount().compareTo(charge.getPaidAmount()) > 0)
                .forEach(
                        charge ->
                                tasks.add(
                                        0,
                                        new Task(
                                                "Học phí "
                                                        + charge.getTermId()
                                                        + " · hạn "
                                                        + charge.getDueOn()
                                                                .format(
                                                                        DateTimeFormatter.ofPattern(
                                                                                "dd/MM/yyyy")),
                                                AcademicReadService.money(
                                                                charge.getAmount()
                                                                        .subtract(
                                                                                charge
                                                                                        .getPaidAmount()))
                                                        + " còn phải đóng. Kiểm tra hoặc gửi đề"
                                                        + " nghị gia hạn nếu cần.",
                                                "/student/academics?view=fees")));

        List<SupportCase> cases =
                supportCases
                        .findByStudent_AccountIdAndStatusInOrderByUpdatedAtDesc(
                                user.accountId(), VISIBLE_CASE_STATUSES)
                        .stream()
                        .limit(4)
                        .toList();
        cases.stream()
                .filter(item -> "WAITING_STUDENT".equals(item.getStatus()))
                .forEach(
                        item ->
                                tasks.add(
                                        0,
                                        new Task(
                                                "Phản hồi yêu cầu " + item.getCaseNumber(),
                                                "Nhân viên đang chờ bạn bổ sung thông tin hoặc trả"
                                                        + " lời trong cuộc trò chuyện.",
                                                "/student/cases/" + item.getCaseId())));

        List<AcademicSession> lessons =
                academic.sessions().stream()
                        .filter(session -> session.getStartsAt().isAfter(LocalDateTime.now()))
                        .limit(2)
                        .toList();
        Set<String> courseCodes =
                academic.ownCourses().stream()
                        .map(AcademicCourse::getCourseCode)
                        .collect(Collectors.toSet());
        List<SchoolPublication> resources =
                publications.list("RESOURCE", "", "", "").stream()
                        .filter(
                                item ->
                                        item.getCourseCode() == null
                                                || courseCodes.contains(item.getCourseCode()))
                        .limit(4)
                        .toList();
        List<SchoolPublication> events =
                publications.myEvents(user).stream()
                        .filter(item -> item.getEndsAt().isAfter(LocalDateTime.now()))
                        .limit(3)
                        .toList();
        List<SchoolPublication> news =
                publications.list("NEWS", "", "", user.campusId()).stream().limit(3).toList();

        return new Day(
                academic,
                lessons,
                directory.roomViews(user.campusId()),
                List.copyOf(tasks),
                cases,
                resources,
                events,
                news);
    }

    public record Task(String title, String description, String url) {}

    public record Day(
            AcademicReadService.Snapshot academic,
            List<AcademicSession> lessons,
            Map<String, SchoolDirectoryService.RoomView> rooms,
            List<Task> tasks,
            List<SupportCase> supportCases,
            List<SchoolPublication> resources,
            List<SchoolPublication> events,
            List<SchoolPublication> news) {}
}
