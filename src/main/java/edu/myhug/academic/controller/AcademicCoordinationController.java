package edu.myhug.academic.controller;

import edu.myhug.academic.service.AcademicCoordinationService;
import edu.myhug.academic.service.AcademicCoordinationService.ScheduleCommand;
import edu.myhug.web.AuthInterceptor;

import jakarta.servlet.http.HttpServletRequest;

import lombok.RequiredArgsConstructor;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Map;

@Controller
@RequiredArgsConstructor
public class AcademicCoordinationController {
    private final AcademicCoordinationService coordination;

    @GetMapping("/staff/academic-schedule")
    public String registrarSchedule(
            @RequestParam(required = false) String campus,
            @RequestParam(required = false) String term,
            @RequestParam(required = false) Long edit,
            HttpServletRequest request,
            Model model) {
        model.addAttribute(
                "schedulePage",
                coordination.schedulePage(AuthInterceptor.current(request), campus, term, edit));
        return "staff/academic-schedule";
    }

    @PostMapping("/staff/academic-schedule")
    public String saveSchedule(
            @RequestParam(required = false) Long editId,
            @RequestParam(required = false) String campusId,
            @RequestParam String className,
            @RequestParam String courseCode,
            @RequestParam String termId,
            @RequestParam String room,
            @RequestParam Long lecturerAccountId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
                    LocalDateTime startsAt,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime endsAt,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
                    LocalDate repeatUntil,
            HttpServletRequest request,
            RedirectAttributes flash) {
        try {
            int count =
                    coordination.schedule(
                            AuthInterceptor.current(request),
                            new ScheduleCommand(
                                    editId,
                                    campusId,
                                    className,
                                    courseCode,
                                    termId,
                                    room,
                                    lecturerAccountId,
                                    startsAt,
                                    endsAt,
                                    repeatUntil));
            flash.addFlashAttribute(
                    "success",
                    editId == null
                            ? "Đã xếp " + count + " buổi học vào lịch sinh viên và giảng viên."
                            : "Đã cập nhật buổi học và thông báo cho sinh viên trong lớp.");
        } catch (RuntimeException error) {
            flash.addFlashAttribute(
                    "error",
                    error.getMessage() == null ? "Không thể lưu lịch học." : error.getMessage());
        }
        return "redirect:/staff/academic-schedule";
    }

    @PostMapping("/staff/academic-schedule/{id}/cancel")
    public String cancelSchedule(
            @PathVariable Long id, HttpServletRequest request, RedirectAttributes flash) {
        try {
            coordination.cancel(AuthInterceptor.current(request), id);
            flash.addFlashAttribute("success", "Đã hủy buổi học và gửi thông báo cho lớp.");
        } catch (RuntimeException error) {
            flash.addFlashAttribute(
                    "error",
                    error.getMessage() == null ? "Không thể hủy buổi học." : error.getMessage());
        }
        return "redirect:/staff/academic-schedule";
    }

    @GetMapping("/lecturer/schedule")
    public String lecturerSchedule(HttpServletRequest request, Model model) {
        model.addAttribute(
                "sessions", coordination.lecturerSchedule(AuthInterceptor.current(request)));
        return "lecturer/schedule";
    }

    @GetMapping("/lecturer/sessions/{id}/attendance")
    public String attendance(@PathVariable Long id, HttpServletRequest request, Model model) {
        model.addAttribute(
                "attendancePage",
                coordination.attendancePage(AuthInterceptor.current(request), id));
        return "lecturer/attendance";
    }

    @PostMapping("/lecturer/sessions/{id}/attendance")
    public String saveAttendance(
            @PathVariable Long id,
            @RequestParam Map<String, String> form,
            HttpServletRequest request,
            RedirectAttributes flash) {
        try {
            coordination.saveAttendance(AuthInterceptor.current(request), id, form);
            flash.addFlashAttribute(
                    "success", "Đã lưu điểm danh. Số buổi và cảnh báo học vụ đã được cập nhật.");
            return "redirect:/lecturer/sessions/" + id + "/attendance";
        } catch (RuntimeException error) {
            flash.addFlashAttribute(
                    "error",
                    error.getMessage() == null ? "Không thể lưu điểm danh." : error.getMessage());
            return "redirect:/lecturer/sessions/" + id + "/attendance";
        }
    }
}
