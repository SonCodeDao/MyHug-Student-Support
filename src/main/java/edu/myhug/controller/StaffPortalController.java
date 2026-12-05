package edu.myhug.controller;

import edu.myhug.domain.*;
import edu.myhug.repository.*;
import edu.myhug.service.*;
import edu.myhug.web.*;

import jakarta.servlet.http.HttpServletRequest;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Controller
@RequiredArgsConstructor
public class StaffPortalController {
    private final StudentApplicationRepository applications;
    private final ProcedureDefinitionRepository procedures;
    private final StudentAppointmentRepository appointments;
    private final AppointmentSlotRepository slots;
    private final AccountRepository accounts;
    private final CampusRepository campuses;
    private final ApplicationService applicationService;
    private final AppointmentService appointmentService;
    private final PortalText text;

    @GetMapping({"/staff/workspace", "/admin/workspace"})
    public String workspace(
            @RequestParam(defaultValue = "") String status,
            @RequestParam(defaultValue = "") String q,
            @RequestParam(defaultValue = "applications") String view,
            @RequestParam(defaultValue = "all") String owner,
            HttpServletRequest request,
            Model model) {
        var user = AuthInterceptor.current(request);
        boolean manager = user.hasRole("DEPARTMENT_MANAGER");
        model.addAttribute(
                "view", !manager && view.equals("appointments") ? "appointments" : "applications");
        var all =
                user.hasRole("ADMIN")
                        ? applications.findAll()
                        : applications.findByCampusIdOrderByUpdatedAtDesc(user.campusId());
        var visible =
                all.stream()
                        .filter(a -> !Set.of("DRAFT", "CANCELLED").contains(a.getStatus()))
                        .filter(a -> !manager || belongsToDepartment(a, user.department()))
                        .toList();
        model.addAttribute(
                "items",
                visible.stream()
                        .filter(a -> status.isBlank() || status.equals(a.getStatus()))
                        .filter(
                                a ->
                                        owner.equals("mine")
                                                ? Objects.equals(
                                                        a.getAssigneeId(), user.accountId())
                                                : owner.equals("unassigned")
                                                        ? a.getAssigneeId() == null
                                                        : true)
                        .filter(
                                a ->
                                        q.isBlank()
                                                || (a.getReference() + a.getPurpose())
                                                        .toLowerCase(Locale.ROOT)
                                                        .contains(
                                                                q.trim().toLowerCase(Locale.ROOT)))
                        .toList());
        model.addAttribute(
                "pending",
                visible.stream()
                        .filter(a -> Set.of("SUBMITTED", "REVIEWING").contains(a.getStatus()))
                        .count());
        model.addAttribute(
                "approvalPending",
                visible.stream().filter(a -> a.getStatus().equals("APPROVAL_PENDING")).count());
        model.addAttribute(
                "waitingInfo",
                visible.stream().filter(a -> a.getStatus().equals("NEEDS_INFO")).count());
        model.addAttribute(
                "overdue",
                visible.stream()
                        .filter(
                                a ->
                                        Set.of("SUBMITTED", "REVIEWING", "APPROVAL_PENDING")
                                                        .contains(a.getStatus())
                                                && a.getDueAt() != null
                                                && a.getDueAt().isBefore(LocalDateTime.now()))
                        .count());
        model.addAttribute(
                "definitions",
                procedures.findAll().stream()
                        .collect(
                                Collectors.toMap(
                                        ProcedureDefinition::getProcedureId, Function.identity())));
        model.addAttribute(
                "accountMap",
                accounts.findAll().stream()
                        .collect(Collectors.toMap(Account::getAccountId, Account::getFullName)));
        var slotMap =
                slots.findAll().stream()
                        .collect(Collectors.toMap(AppointmentSlot::getSlotId, Function.identity()));
        model.addAttribute("slotMap", slotMap);
        model.addAttribute(
                "bookings",
                appointments.findAll().stream()
                        .filter(
                                a ->
                                        user.hasRole("ADMIN")
                                                || slotMap.get(a.getSlotId())
                                                        .getCampusId()
                                                        .equals(user.campusId()))
                        .sorted(Comparator.comparing(StudentAppointment::getCreatedAt).reversed())
                        .toList());
        model.addAttribute("status", status);
        model.addAttribute("q", q);
        model.addAttribute("owner", owner);
        return "portal/workspace";
    }

    @PostMapping({"/staff/applications/{id}/review", "/admin/applications/{id}/review"})
    public String review(
            @PathVariable long id,
            @RequestParam String action,
            @RequestParam(defaultValue = "") String note,
            HttpServletRequest request,
            RedirectAttributes flash) {
        var user = AuthInterceptor.current(request);
        try {
            applicationService.review(id, action, note, user);
            flash.addFlashAttribute(
                    "success",
                    text.t(
                            "Đã cập nhật hồ sơ và thông báo cho sinh viên.",
                            "Application updated and student notified."));
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/" + (user.hasRole("ADMIN") ? "admin" : "staff") + "/applications/" + id;
    }

    @PostMapping({"/staff/applications/{id}/assign", "/admin/applications/{id}/assign"})
    public String assign(
            @PathVariable long id,
            @RequestParam Long assigneeId,
            @RequestParam String reason,
            HttpServletRequest request,
            RedirectAttributes flash) {
        var user = AuthInterceptor.current(request);
        try {
            applicationService.assign(id, assigneeId, reason, user);
            flash.addFlashAttribute(
                    "success",
                    text.t(
                            "Đã ghi nhận người phụ trách và bàn giao hồ sơ.",
                            "The processor and handoff have been recorded."));
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/" + (user.hasRole("ADMIN") ? "admin" : "staff") + "/applications/" + id;
    }

    @PostMapping({"/staff/applications/{id}/result-files", "/admin/applications/{id}/result-files"})
    public String uploadResult(
            @PathVariable long id,
            @RequestParam MultipartFile file,
            HttpServletRequest request,
            RedirectAttributes flash) {
        var user = AuthInterceptor.current(request);
        try {
            applicationService.uploadResult(id, file, user);
            flash.addFlashAttribute(
                    "success",
                    text.t(
                            "Đã đính kèm tài liệu kết quả. Sinh viên tải được sau khi hồ sơ được"
                                    + " duyệt.",
                            "Result file attached. The student can download it after approval."));
        } catch (IOException | IllegalArgumentException e) {
            flash.addFlashAttribute(
                    "error",
                    e instanceof IOException
                            ? text.t(
                                    "Không đọc được tệp. Vui lòng thử lại.",
                                    "Could not read the file. Please try again.")
                            : e.getMessage());
        }
        return "redirect:/" + (user.hasRole("ADMIN") ? "admin" : "staff") + "/applications/" + id;
    }

    @PostMapping({"/staff/appointments/{id}/outcome", "/admin/appointments/{id}/outcome"})
    public String outcome(
            @PathVariable Long id,
            @RequestParam String status,
            @RequestParam String outcome,
            HttpServletRequest request,
            RedirectAttributes flash) {
        var user = AuthInterceptor.current(request);
        try {
            appointmentService.outcome(id, status, outcome, user);
            flash.addFlashAttribute("success", text.t("Đã ghi nhận kết quả.", "Outcome saved."));
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/"
                + (user.hasRole("ADMIN") ? "admin" : "staff")
                + "/workspace?view=appointments";
    }

    @GetMapping("/admin/portal")
    public String settings(@RequestParam(required = false) String edit, Model model) {
        model.addAttribute("procedures", procedures.findAll());
        model.addAttribute(
                "editProcedure", edit == null ? null : procedures.findById(edit).orElse(null));
        model.addAttribute(
                "slots",
                slots.findAll().stream()
                        .sorted(Comparator.comparing(AppointmentSlot::getStartsAt))
                        .toList());
        model.addAttribute(
                "staff",
                accounts.findByRoleInAndActiveTrueOrderByFullNameAsc(
                        List.of("STAFF", "SUPERVISOR")));
        model.addAttribute("campuses", campuses.findByActiveTrueOrderByNameAsc());
        return "portal/settings";
    }

    @PostMapping("/admin/procedures")
    public String saveProcedure(
            @RequestParam String procedureId,
            @RequestParam String title,
            @RequestParam String category,
            @RequestParam String description,
            @RequestParam String requirements,
            @RequestParam String department,
            @RequestParam int processingDays,
            @RequestParam(defaultValue = "") String fieldsSpec,
            @RequestParam(defaultValue = "false") boolean active,
            RedirectAttributes flash) {
        try {
            if (!procedureId.matches("[a-z0-9-]{2,40}")
                    || title.isBlank()
                    || title.length() > 180
                    || category.isBlank()
                    || category.length() > 80
                    || description.isBlank()
                    || description.length() > 1200
                    || requirements.isBlank()
                    || requirements.length() > 1200
                    || department.isBlank()
                    || department.length() > 100
                    || processingDays < 1
                    || processingDays > 30)
                throw new IllegalArgumentException(
                        text.t(
                                "Kiểm tra thông tin thủ tục và thời hạn 1–30 ngày.",
                                "Check procedure fields and a processing time of 1–30 days."));
            var item = procedures.findById(procedureId).orElseGet(ProcedureDefinition::new);
            item.setProcedureId(procedureId);
            item.setTitle(title.trim());
            if (fieldsSpec.length() > 2000)
                throw new IllegalArgumentException("Cấu hình biểu mẫu tối đa 2.000 ký tự.");
            Set<String> fieldKeys = new HashSet<>();
            for (String line : fieldsSpec.split(";")) {
                if (line.isBlank()) continue;
                String[] parts = line.trim().split("\\|", -1);
                if (parts.length != 4
                        || !parts[0].matches("[a-z][a-zA-Z0-9]{0,29}")
                        || parts[1].isBlank()
                        || parts[1].length() > 100
                        || !Set.of("text", "number", "date").contains(parts[2])
                        || !Set.of("required", "optional").contains(parts[3])
                        || !fieldKeys.add(parts[0])
                        || fieldKeys.size() > 10)
                    throw new IllegalArgumentException(
                            "Cấu hình trường không hợp lệ. Ví dụ: semester|Học kỳ|text|required");
            }
            item.setFieldsSpec(fieldsSpec.trim());
            item.setCategory(category.trim());
            item.setDescription(description.trim());
            item.setRequirements(requirements.trim());
            item.setDepartment(department.trim());
            item.setProcessingDays(processingDays);
            item.setActive(active);
            procedures.save(item);
            flash.addFlashAttribute("success", text.t("Đã lưu thủ tục.", "Procedure saved."));
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin/portal";
    }

    @PostMapping("/admin/appointment-slots")
    public String slot(
            @RequestParam Long staffId,
            @RequestParam String campusId,
            @RequestParam String topic,
            @RequestParam String location,
            @RequestParam String startsAt,
            @RequestParam String endsAt,
            RedirectAttributes flash) {
        try {
            appointmentService.createSlot(
                    staffId,
                    campusId,
                    topic,
                    location,
                    LocalDateTime.parse(startsAt),
                    LocalDateTime.parse(endsAt));
            flash.addFlashAttribute(
                    "success", text.t("Đã mở khung giờ tư vấn.", "Appointment time slot created."));
        } catch (IllegalArgumentException | java.time.format.DateTimeParseException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin/portal";
    }

    @PostMapping("/admin/appointment-slots/{id}/close")
    public String closeSlot(@PathVariable Long id, RedirectAttributes flash) {
        try {
            appointmentService.closeSlot(id);
            flash.addFlashAttribute("success", text.t("Đã đóng khung giờ.", "Time slot closed."));
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin/portal";
    }

    private boolean belongsToDepartment(StudentApplication application, String department) {
        if (department == null) return false;
        return procedures
                .findById(application.getProcedureId())
                .map(
                        procedure ->
                                procedure.getDepartment() != null
                                        && procedure.getDepartment().equalsIgnoreCase(department))
                .orElse(false);
    }
}
