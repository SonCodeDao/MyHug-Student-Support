package edu.myhug.academic.controller;

import edu.myhug.academic.GradeSimulationForm;
import edu.myhug.academic.service.*;
import edu.myhug.web.AuthInterceptor;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

import lombok.RequiredArgsConstructor;

import org.springframework.http.*;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.nio.charset.StandardCharsets;
import java.util.Set;

@Controller
@RequestMapping("/student/academics")
@RequiredArgsConstructor
public class AcademicController {
    private final AcademicReadService academics;
    private final GradeCalculator calculator;
    private final SchoolCatalog catalog;
    private final edu.myhug.campus.service.SchoolDirectoryService directory;
    private final AcademicRegistrationService registrations;

    @GetMapping
    public String academic(
            @RequestParam(defaultValue = "grades") String view,
            @RequestParam(defaultValue = "") String term,
            @RequestParam(defaultValue = "") String course,
            HttpServletRequest request,
            Model model,
            RedirectAttributes flash) {
        try {
            var data = academics.snapshot(AuthInterceptor.current(request), term);
            var form = new GradeSimulationForm();
            String selected =
                    course.isBlank()
                            ? data.ownCourses().stream()
                                            .anyMatch(c -> c.getCourseCode().equals("JAV203"))
                                    ? "JAV203"
                                    : data.ownCourses().get(0).getCourseCode()
                            : course;
            form.setCourseCode(selected);
            model.addAttribute("simulation", form);
            populate(view, term, request, model, data, form);
            return "portal/academic";
        } catch (IllegalArgumentException invalid) {
            flash.addFlashAttribute("error", invalid.getMessage());
            return "redirect:/student";
        }
    }

    @PostMapping("/calculate")
    public String calculate(
            @Valid @ModelAttribute("simulation") GradeSimulationForm form,
            BindingResult binding,
            HttpServletRequest request,
            Model model,
            RedirectAttributes flash) {
        try {
            var data = academics.snapshot(AuthInterceptor.current(request), "");
            var course =
                    academics.ownCourse(AuthInterceptor.current(request), form.getCourseCode());
            if (!binding.hasErrors())
                model.addAttribute(
                        "calculation",
                        calculator.calculate(
                                form.getCoursework(),
                                form.getExam(),
                                form.getAttendance(),
                                course));
            populate("calculator", "", request, model, data, form);
            return "portal/academic";
        } catch (IllegalArgumentException invalid) {
            flash.addFlashAttribute("error", invalid.getMessage());
            return "redirect:/student/academics?view=calculator";
        }
    }

    @GetMapping(value = "/grades.csv", produces = "text/csv;charset=UTF-8")
    public ResponseEntity<byte[]> export(HttpServletRequest request) {
        var data = academics.snapshot(AuthInterceptor.current(request), "");
        var csv =
                new StringBuilder(
                        "\uFEFFMSSV,Học kỳ,Mã học phần,Học phần,Tín chỉ,Lần học,Quá trình,Thi,Tổng"
                                + " kết,Điểm chữ,Trạng thái,Buổi đã diễn ra,Có mặt,Vắng,Chuyên cần"
                                + " (%)\r\n");
        for (var row : data.grades()) {
            String[] values = {
                data.student().getStudentCode(),
                row.termName(),
                row.course().getCourseCode(),
                row.course().getName(),
                "" + row.course().getCredits(),
                "" + row.enrollment().getAttempt(),
                row.enrollment().getCourseworkScore() == null
                        ? ""
                        : row.enrollment().getCourseworkScore().toPlainString(),
                row.enrollment().getExamScore() == null
                        ? ""
                        : row.enrollment().getExamScore().toPlainString(),
                row.result() == null ? "" : row.result().total().toPlainString(),
                row.result() == null ? "" : row.result().letter(),
                row.enrollment().getStatus(),
                "" + row.enrollment().getSessionsHeld(),
                "" + row.enrollment().getSessionsAttended(),
                "" + row.enrollment().getSessionsAbsent(),
                row.enrollment().getAttendance().toPlainString()
            };
            csv.append(
                            java.util.Arrays.stream(values)
                                    .map(this::csvCell)
                                    .collect(java.util.stream.Collectors.joining(",")))
                    .append("\r\n");
        }
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=MyHug-bang-diem.csv")
                .body(csv.toString().getBytes(StandardCharsets.UTF_8));
    }

    private String csvCell(String value) {
        return "\"" + (value.matches("^[=+@-].*") ? "'" : "") + value.replace("\"", "\"\"") + "\"";
    }

    private void populate(
            String view,
            String term,
            HttpServletRequest request,
            Model model,
            AcademicReadService.Snapshot data,
            GradeSimulationForm form) {
        model.addAttribute("data", data);
        model.addAttribute("schoolName", catalog.name());
        String safeView =
                Set.of(
                                        "grades",
                                        "attendance",
                                        "schedule",
                                        "fees",
                                        "program",
                                        "calculator",
                                        "registration")
                                .contains(view)
                        ? view
                        : "grades";
        model.addAttribute("view", safeView);
        model.addAttribute("term", term);
        model.addAttribute(
                "selectedCourse",
                academics.ownCourse(AuthInterceptor.current(request), form.getCourseCode()));
        model.addAttribute(
                "attendanceAlerts",
                data.grades().stream()
                        .filter(AcademicReadService.GradeRow::attendanceAtRisk)
                        .toList());
        model.addAttribute("attendanceSummary", academics.attendanceSummary(data));
        model.addAttribute("tuitionUnit", catalog.tuitionPerCredit());
        model.addAttribute("roomDetails", directory.roomViews(data.student().getCampusId()));
        if (safeView.equals("registration"))
            model.addAttribute(
                    "registrationDashboard",
                    registrations.dashboard(AuthInterceptor.current(request)));
    }

    @PostMapping("/registration")
    public String register(
            @RequestParam String sectionCode,
            HttpServletRequest request,
            RedirectAttributes flash) {
        try {
            registrations.register(sectionCode, AuthInterceptor.current(request));
            flash.addFlashAttribute("success", "Đăng ký lớp học phần thành công.");
        } catch (IllegalArgumentException invalid) {
            flash.addFlashAttribute("error", invalid.getMessage());
        }
        return "redirect:/student/academics?view=registration";
    }

    @PostMapping("/registration/{registrationId}/change")
    public String requestScheduleChange(
            @PathVariable long registrationId,
            @RequestParam String targetSectionCode,
            @RequestParam String reason,
            HttpServletRequest request,
            RedirectAttributes flash) {
        try {
            registrations.requestChange(
                    registrationId, targetSectionCode, reason, AuthInterceptor.current(request));
            flash.addFlashAttribute(
                    "success",
                    "Đã gửi yêu cầu đổi lớp. Phòng Đào tạo sẽ xem xét trước khi cập nhật lịch.");
        } catch (IllegalArgumentException invalid) {
            flash.addFlashAttribute("error", invalid.getMessage());
        }
        return "redirect:/student/academics?view=registration";
    }
}
