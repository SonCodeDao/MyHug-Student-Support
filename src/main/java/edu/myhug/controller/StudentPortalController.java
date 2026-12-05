package edu.myhug.controller;

import edu.myhug.domain.*;
import edu.myhug.repository.*;
import edu.myhug.service.*;
import edu.myhug.web.*;

import jakarta.servlet.http.HttpServletRequest;

import lombok.RequiredArgsConstructor;

import org.springframework.http.*;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Controller
@RequiredArgsConstructor
public class StudentPortalController {
    private final ProcedureDefinitionRepository procedures;
    private final StudentApplicationRepository applications;
    private final ApplicationAttachmentRepository attachments;
    private final ApplicationEventRepository events;
    private final AppointmentSlotRepository slots;
    private final StudentAppointmentRepository appointments;
    private final AccountRepository accounts;
    private final NotificationRepository notifications;
    private final KnowledgeArticleRepository articles;
    private final CampusRepository campuses;
    private final ApplicationService applicationService;
    private final AppointmentService appointmentService;
    private final PortalText text;
    private final ResultPdfService pdfService;

    @GetMapping("/student/procedures")
    public String procedures(
            @RequestParam(defaultValue = "") String q,
            @RequestParam(defaultValue = "") String category,
            Model model) {
        var all = procedures.findByActiveTrueOrderByCategoryAscTitleAsc();
        model.addAttribute(
                "procedures",
                all.stream()
                        .filter(p -> category.isBlank() || p.getCategory().equals(category))
                        .filter(
                                p ->
                                        q.isBlank()
                                                || (p.getTitle() + " " + p.getDescription())
                                                        .toLowerCase(Locale.ROOT)
                                                        .contains(
                                                                q.trim().toLowerCase(Locale.ROOT)))
                        .toList());
        model.addAttribute(
                "categories",
                all.stream().map(ProcedureDefinition::getCategory).distinct().toList());
        model.addAttribute("q", q);
        model.addAttribute("category", category);
        return "portal/procedures";
    }

    @PostMapping("/student/applications")
    public String draft(
            @RequestParam String procedureId,
            HttpServletRequest request,
            RedirectAttributes flash) {
        try {
            var item = applicationService.draft(procedureId, AuthInterceptor.current(request));
            return "redirect:/student/applications/" + item.getApplicationId();
        } catch (IllegalArgumentException error) {
            flash.addFlashAttribute("error", error.getMessage());
            return "redirect:/student/procedures";
        }
    }

    @GetMapping("/student/applications")
    public String applications(
            @RequestParam(defaultValue = "") String status,
            @RequestParam(defaultValue = "") String q,
            HttpServletRequest request,
            Model model) {
        var list =
                applications.findByStudentIdOrderByUpdatedAtDesc(
                        AuthInterceptor.current(request).accountId());
        model.addAttribute(
                "items",
                list.stream()
                        .filter(a -> status.isBlank() || status.equals(a.getStatus()))
                        .filter(
                                a ->
                                        q.isBlank()
                                                || (a.getReference()
                                                                + " "
                                                                + a.getPurpose()
                                                                + " "
                                                                + a.getProcedureId())
                                                        .toLowerCase(Locale.ROOT)
                                                        .contains(
                                                                q.trim().toLowerCase(Locale.ROOT)))
                        .toList());
        model.addAttribute("status", status);
        model.addAttribute("q", q);
        definitions(model);
        return "portal/applications";
    }

    @GetMapping({
        "/student/applications/{id}",
        "/staff/applications/{id}",
        "/admin/applications/{id}"
    })
    public String detail(
            @PathVariable long id,
            HttpServletRequest request,
            Model model,
            RedirectAttributes flash) {
        try {
            var user = AuthInterceptor.current(request);
            var item = applicationService.accessible(id, user);
            var definition = procedures.findById(item.getProcedureId()).orElseThrow();
            model.addAttribute("item", item);
            model.addAttribute("definition", definition);
            model.addAttribute("procedureFields", applicationService.fields(definition));
            model.addAttribute(
                    "fieldValues",
                    model.containsAttribute("oldFields")
                            ? model.getAttribute("oldFields")
                            : applicationService.formData(item));
            model.addAttribute(
                    "studentAccount", accounts.findById(item.getStudentId()).orElseThrow());
            model.addAttribute(
                    "assignedStaff",
                    item.getAssigneeId() == null
                            ? null
                            : accounts.findById(item.getAssigneeId()).orElse(null));
            model.addAttribute(
                    "decisionMaker",
                    item.getDecisionById() == null
                            ? null
                            : accounts.findById(item.getDecisionById()).orElse(null));
            String department = definition.getDepartment();
            boolean canTransfer =
                    user.hasRole("ADMIN")
                            || user.hasRole("DEPARTMENT_MANAGER")
                            || (user.hasRole("STAFF")
                                    && Objects.equals(item.getAssigneeId(), user.accountId()));
            model.addAttribute(
                    "assignableStaff",
                    canTransfer && department != null
                            ? assignableStaff(item.getCampusId(), department)
                            : List.of());
            model.addAttribute("canTransfer", canTransfer);
            model.addAttribute(
                    "attachments",
                    attachments.findByApplicationIdAndAttachmentTypeOrderByUploadedAtAsc(
                            id, "STUDENT"));
            model.addAttribute("resultAttachments", applicationService.resultAttachments(id, user));
            model.addAttribute(
                    "canUploadResult",
                    (user.hasRole("STAFF")
                                    && "REVIEWING".equals(item.getStatus())
                                    && Objects.equals(item.getAssigneeId(), user.accountId()))
                            || ((user.hasRole("DEPARTMENT_MANAGER") || user.hasRole("ADMIN"))
                                    && ("APPROVAL_PENDING".equals(item.getStatus())
                                            || "APPROVED".equals(item.getStatus()))
                                    && !Objects.equals(item.getAssigneeId(), user.accountId())));
            model.addAttribute(
                    "events",
                    events.findByApplicationIdOrderByCreatedAtAscEventIdAsc(id).stream()
                            .filter(e -> !user.hasRole("STUDENT") || !e.isInternal())
                            .toList());
            model.addAttribute(
                    "editable",
                    user.hasRole("STUDENT")
                            && Set.of("DRAFT", "NEEDS_INFO").contains(item.getStatus()));
            model.addAttribute("staffView", !user.hasRole("STUDENT"));
            return "portal/application-detail";
        } catch (IllegalArgumentException error) {
            flash.addFlashAttribute("error", error.getMessage());
            return "redirect:/student/applications";
        }
    }

    @PostMapping("/student/applications/{id}/save")
    public String save(
            @PathVariable long id,
            @RequestParam(defaultValue = "") String purpose,
            @RequestParam(defaultValue = "") String details,
            @RequestParam(defaultValue = "ONLINE") String delivery,
            @RequestParam(defaultValue = "save") String action,
            HttpServletRequest request,
            RedirectAttributes flash) {
        Map<String, String> fields = new LinkedHashMap<>();
        request.getParameterMap()
                .forEach(
                        (key, values) -> {
                            if (key.startsWith("field_") && values.length > 0)
                                fields.put(key, values[0]);
                        });
        try {
            applicationService.save(
                    id,
                    purpose,
                    details,
                    delivery,
                    "submit".equals(action),
                    fields,
                    AuthInterceptor.current(request));
            success(flash);
        } catch (IllegalArgumentException error) {
            flash.addFlashAttribute("error", error.getMessage());
            flash.addFlashAttribute("oldPurpose", purpose);
            flash.addFlashAttribute("oldDetails", details);
            Map<String, String> old = new LinkedHashMap<>();
            fields.forEach((key, value) -> old.put(key.substring(6), value));
            flash.addFlashAttribute("oldFields", old);
        }
        return "redirect:/student/applications/" + id;
    }

    @PostMapping("/student/applications/{id}/upload")
    public String upload(
            @PathVariable long id,
            @RequestParam MultipartFile file,
            HttpServletRequest request,
            RedirectAttributes flash) {
        try {
            applicationService.upload(id, file, AuthInterceptor.current(request));
            success(flash);
        } catch (IllegalArgumentException | IOException error) {
            flash.addFlashAttribute(
                    "error",
                    error instanceof IOException
                            ? text.t(
                                    "Không thể đọc tệp. Thử lại.",
                                    "Cannot read the file. Try again.")
                            : error.getMessage());
        }
        return "redirect:/student/applications/" + id;
    }

    @GetMapping({"/student/attachments/{id}", "/staff/attachments/{id}", "/admin/attachments/{id}"})
    @ResponseBody
    public ResponseEntity<byte[]> attachment(@PathVariable long id, HttpServletRequest request) {
        try {
            var file =
                    attachments
                            .findById(id)
                            .orElseThrow(() -> new IllegalArgumentException("Missing"));
            file = applicationService.attachment(id, AuthInterceptor.current(request));
            return ResponseEntity.ok()
                    .header(
                            HttpHeaders.CONTENT_DISPOSITION,
                            ContentDisposition.attachment()
                                    .filename(file.getFilename(), StandardCharsets.UTF_8)
                                    .build()
                                    .toString())
                    .header("X-Content-Type-Options", "nosniff")
                    .cacheControl(CacheControl.noStore())
                    .contentType(MediaType.parseMediaType(file.getContentType()))
                    .body(file.getContent());
        } catch (IllegalArgumentException e) {
            return ResponseEntity.notFound().build();
        }
    }

    @PostMapping("/student/applications/{applicationId}/attachments/{id}/remove")
    public String remove(
            @PathVariable long applicationId,
            @PathVariable long id,
            HttpServletRequest request,
            RedirectAttributes flash) {
        try {
            applicationService.removeAttachment(id, AuthInterceptor.current(request));
            success(flash);
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/student/applications/" + applicationId;
    }

    @PostMapping("/student/applications/{id}/cancel")
    public String cancel(
            @PathVariable long id, HttpServletRequest request, RedirectAttributes flash) {
        try {
            applicationService.cancel(id, AuthInterceptor.current(request));
            success(flash);
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/student/applications/" + id;
    }

    @GetMapping("/student/documents")
    public String documents(HttpServletRequest request, Model model) {
        model.addAttribute(
                "items",
                applications
                        .findByStudentIdOrderByUpdatedAtDesc(
                                AuthInterceptor.current(request).accountId())
                        .stream()
                        .filter(a -> a.getStatus().equals("APPROVED"))
                        .toList());
        definitions(model);
        return "portal/documents";
    }

    @GetMapping("/student/applications/{id}/result")
    public String result(
            @PathVariable long id,
            HttpServletRequest request,
            Model model,
            RedirectAttributes flash) {
        try {
            var item = applicationService.accessible(id, AuthInterceptor.current(request));
            if (!item.getStatus().equals("APPROVED"))
                throw new IllegalArgumentException(
                        text.t(
                                "Hồ sơ chưa có kết quả được duyệt.",
                                "This application has no approved result."));
            model.addAttribute("item", item);
            model.addAttribute(
                    "definition", procedures.findById(item.getProcedureId()).orElseThrow());
            model.addAttribute(
                    "studentAccount", accounts.findById(item.getStudentId()).orElseThrow());
            return "portal/result";
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
            return "redirect:/student/documents";
        }
    }

    @GetMapping("/student/applications/{id}/result.pdf")
    @ResponseBody
    public ResponseEntity<byte[]> downloadResult(
            @PathVariable long id, HttpServletRequest request) {
        try {
            var item = applicationService.accessible(id, AuthInterceptor.current(request));
            if (!item.getStatus().equals("APPROVED")) return ResponseEntity.notFound().build();
            byte[] pdf =
                    pdfService.create(
                            item,
                            accounts.findById(item.getStudentId()).orElseThrow(),
                            procedures.findById(item.getProcedureId()).orElseThrow());
            return ResponseEntity.ok()
                    .contentType(MediaType.APPLICATION_PDF)
                    .cacheControl(CacheControl.noStore())
                    .header(
                            HttpHeaders.CONTENT_DISPOSITION,
                            ContentDisposition.attachment()
                                    .filename(item.getReference() + ".pdf")
                                    .build()
                                    .toString())
                    .body(pdf);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.notFound().build();
        } catch (IOException e) {
            return ResponseEntity.status(503)
                    .contentType(MediaType.TEXT_PLAIN)
                    .body(
                            text.t(
                                            "Chưa thể tạo PDF. Mở kết quả và dùng chức năng In /"
                                                    + " Lưu thành PDF.",
                                            "PDF is unavailable. Open the result and use Print /"
                                                    + " Save as PDF.")
                                    .getBytes(StandardCharsets.UTF_8));
        }
    }

    @GetMapping("/student/appointments")
    public String appointments(
            @RequestParam(required = false) Long changeId,
            HttpServletRequest request,
            Model model) {
        var user = AuthInterceptor.current(request);
        var my = appointments.findByStudentIdOrderByCreatedAtDesc(user.accountId());
        var free =
                slots
                        .findByCampusIdAndActiveTrueAndStartsAtAfterOrderByStartsAtAsc(
                                user.campusId(), LocalDateTime.now())
                        .stream()
                        .filter(s -> !appointments.existsBySlotIdAndStatus(s.getSlotId(), "BOOKED"))
                        .toList();
        model.addAttribute("slots", free);
        model.addAttribute("bookings", my);
        model.addAttribute(
                "slotMap",
                slots.findAll().stream()
                        .collect(
                                Collectors.toMap(AppointmentSlot::getSlotId, Function.identity())));
        model.addAttribute(
                "changing",
                changeId == null
                        ? null
                        : my.stream()
                                .filter(
                                        a ->
                                                a.getAppointmentId().equals(changeId)
                                                        && a.getStatus().equals("BOOKED"))
                                .findFirst()
                                .orElse(null));
        return "portal/appointments";
    }

    @PostMapping("/student/appointments")
    public String book(
            @RequestParam Long slotId,
            @RequestParam String topic,
            @RequestParam(defaultValue = "") String note,
            @RequestParam String mode,
            @RequestParam(required = false) Long changeId,
            HttpServletRequest request,
            RedirectAttributes flash) {
        try {
            appointmentService.book(
                    slotId, topic, note, mode, changeId, AuthInterceptor.current(request));
            success(flash);
        } catch (IllegalArgumentException
                | org.springframework.dao.DataIntegrityViolationException e) {
            flash.addFlashAttribute(
                    "error",
                    e instanceof IllegalArgumentException
                            ? e.getMessage()
                            : text.t(
                                    "Giờ hẹn vừa có người đặt. Chọn giờ khác.",
                                    "That time was just booked. Choose another one."));
        }
        return "redirect:/student/appointments";
    }

    @PostMapping("/student/appointments/{id}/cancel")
    public String cancelAppointment(
            @PathVariable Long id, HttpServletRequest request, RedirectAttributes flash) {
        try {
            appointmentService.cancel(id, AuthInterceptor.current(request));
            success(flash);
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/student/appointments";
    }

    @GetMapping("/student/notifications")
    public String notifications(
            @RequestParam(defaultValue = "0") int page, HttpServletRequest request, Model model) {
        var result =
                notifications.findByAccount_AccountIdOrderByCreatedAtDesc(
                        AuthInterceptor.current(request).accountId(),
                        org.springframework.data.domain.PageRequest.of(Math.max(0, page), 20));
        model.addAttribute("notifications", result.getContent());
        model.addAttribute("notificationPage", result);
        return "portal/notifications";
    }

    @PostMapping("/student/notifications/read-all")
    public String readAll(HttpServletRequest request, RedirectAttributes flash) {
        notifications.markAllRead(
                AuthInterceptor.current(request).accountId(), LocalDateTime.now());
        success(flash);
        return "redirect:/student/notifications";
    }

    @PostMapping("/student/notifications/{id}/open")
    public String openNotification(@PathVariable Long id, HttpServletRequest request) {
        var note =
                notifications
                        .findByNotificationIdAndAccount_AccountId(
                                id, AuthInterceptor.current(request).accountId())
                        .orElse(null);
        if (note == null) return "redirect:/student/notifications";
        note.setReadAt(LocalDateTime.now());
        notifications.save(note);
        String action = note.getActionUrl();
        return "redirect:"
                + (action != null
                                && action.matches(
                                        "/student/(applications/[0-9]+|appointments|enquiries|documents)")
                        ? action
                        : "/student/enquiries");
    }

    @GetMapping("/student/profile")
    public String profile(HttpServletRequest request, Model model) {
        var a = accounts.findById(AuthInterceptor.current(request).accountId()).orElseThrow();
        model.addAttribute("profile", a);
        model.addAttribute(
                "campusName",
                a.getCampus() == null
                        ? "—"
                        : campuses.findById(AuthInterceptor.current(request).campusId())
                                .map(Campus::getName)
                                .orElse("—"));
        return "portal/profile";
    }

    @PostMapping("/student/profile")
    public String profile(
            @RequestParam String email,
            @RequestParam String phone,
            HttpServletRequest request,
            RedirectAttributes flash) {
        try {
            email = email.trim();
            phone = phone.trim();
            if (!email.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")
                    || email.length() > 160
                    || !phone.matches("0[0-9]{9}"))
                throw new IllegalArgumentException(
                        text.t(
                                "Email hoặc số điện thoại không hợp lệ.",
                                "Invalid email or phone number."));
            var a = accounts.findById(AuthInterceptor.current(request).accountId()).orElseThrow();
            if (accounts.existsByEmailIgnoreCaseAndAccountIdNot(email, a.getAccountId()))
                throw new IllegalArgumentException(
                        text.t("Email đã được sử dụng.", "Email is already in use."));
            a.setEmail(email);
            a.setPhone(phone);
            accounts.save(a);
            success(flash);
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/student/profile";
    }

    @GetMapping("/student/guides")
    public String guides(@RequestParam(defaultValue = "") String q, Model model) {
        model.addAttribute(
                "articles",
                articles.findByStatusOrderByTopicAscTitleAsc("PUBLISHED").stream()
                        .filter(
                                a ->
                                        q.isBlank()
                                                || (a.getTitle() + a.getBody())
                                                        .toLowerCase(Locale.ROOT)
                                                        .contains(
                                                                q.trim().toLowerCase(Locale.ROOT)))
                        .toList());
        model.addAttribute("q", q);
        return "portal/guides";
    }

    private List<Account> assignableStaff(String campusId, String department) {
        return accounts
                .findByCampus_CampusIdAndDepartmentIgnoreCaseAndRoleInAndActiveTrueOrderByFullNameAsc(
                        campusId, department, List.of("STAFF"));
    }

    private void definitions(Model model) {
        model.addAttribute(
                "definitions",
                procedures.findAll().stream()
                        .collect(
                                Collectors.toMap(
                                        ProcedureDefinition::getProcedureId, Function.identity())));
    }

    private void success(RedirectAttributes flash) {
        flash.addFlashAttribute("success", text.t("Đã lưu thay đổi.", "Changes saved."));
    }
}
