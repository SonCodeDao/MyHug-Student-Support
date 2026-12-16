package edu.myhug.controller;

import edu.myhug.domain.*;
import edu.myhug.repository.*;
import edu.myhug.service.*;
import edu.myhug.web.*;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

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
  private final TemporaryStudentCardService temporaryCards;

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
                            .contains(q.trim().toLowerCase(Locale.ROOT)))
            .toList());
    model.addAttribute(
        "categories", all.stream().map(ProcedureDefinition::getCategory).distinct().toList());
    model.addAttribute("q", q);
    model.addAttribute("category", category);
    return "portal/procedures";
  }

  @PostMapping("/student/applications")
  public String draft(
      @RequestParam String procedureId, HttpServletRequest request, RedirectAttributes flash) {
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
                        || (a.getDisplayReference() + " " + a.getReference() + " " + a.getPurpose() + " " + a.getProcedureId())
                            .toLowerCase(Locale.ROOT)
                            .contains(q.trim().toLowerCase(Locale.ROOT)))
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
      @PathVariable long id, HttpServletRequest request, Model model, RedirectAttributes flash) {
    try {
      var user = AuthInterceptor.current(request);
      var item = applicationService.accessible(id, user);
      var definition = procedures.findById(item.getProcedureId()).orElseThrow();
      model.addAttribute("item", item);
      model.addAttribute("definition", definition);
      var procedureFields = applicationService.fields(definition);
      var savedFields = applicationService.formData(item);
      model.addAttribute("procedureFields", procedureFields);
      model.addAttribute("filledProcedureFields", procedureFields.stream()
          .filter(field -> !Objects.toString(savedFields.get(field.key()), "").isBlank())
          .toList());
      model.addAttribute("requiresPurpose", applicationService.requiresPurpose(definition));
      model.addAttribute("needsIdPhoto", definition.isIdPhotoRequired() && !applicationService.hasIdPhoto(id));
      model.addAttribute(
          "fieldValues",
          model.containsAttribute("oldFields")
              ? model.getAttribute("oldFields")
              : savedFields);
      model.addAttribute("studentAccount", accounts.findById(item.getStudentId()).orElseThrow());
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
      String department = applicationService.routingDepartment(item);
      boolean canTransfer = !ApplicationService.adminReadOnly(item, user) && (
          user.hasRole("ADMIN")
              || (user.hasRole("DEPARTMENT_MANAGER") && user.department() != null
                  && user.department().equalsIgnoreCase(department))
              || (user.hasRole("STAFF") && Objects.equals(item.getAssigneeId(), user.accountId())));
      model.addAttribute(
          "assignableStaff",
          canTransfer && department != null
              ? assignableStaff(item.getCampusId(), department).stream()
                  .filter(person -> !Objects.equals(person.getAccountId(), item.getAssigneeId()))
                  .toList()
              : List.of());
      boolean invited = user.hasRole("STAFF")
          && Objects.equals(item.getPendingAssigneeId(), user.accountId());
      model.addAttribute("canTransfer", canTransfer && ApplicationService.canAssign(item));
      model.addAttribute("referralRecipients", applicationService.referralRecipients(item, user));
      model.addAttribute("invitedToHandoff", invited);
      model.addAttribute("handoffExpired", ApplicationService.handoffExpired(item, java.time.LocalDateTime.now()));
      model.addAttribute("pendingProcessor",
          (canTransfer || invited) && item.getPendingAssigneeId() != null
              ? accounts.findById(item.getPendingAssigneeId()).orElse(null)
              : null);
      boolean canDecide = applicationService.canDecide(item, user);
      boolean sourceManager = canTransfer && (user.hasRole("ADMIN") || user.hasRole("DEPARTMENT_MANAGER"));
      boolean receivingManager = user.hasRole("DEPARTMENT_MANAGER") && user.department() != null
          && user.department().equalsIgnoreCase(item.getPendingDepartment());
      model.addAttribute("routingDepartment", department);
      model.addAttribute("sourceManager", sourceManager);
      model.addAttribute("receivingManager", receivingManager);
      model.addAttribute("routingOptions", sourceManager && ApplicationService.canAssign(item)
          && item.getPendingDepartment() == null && item.getPendingAssigneeId() == null
          ? applicationService.availableDestinationDepartments(item) : List.of());
      model.addAttribute("canDecide", canDecide);
      var reviewer = item.getReviewerOverrideId() == null
          ? null : accounts.findByAccountId(item.getReviewerOverrideId()).orElse(null);
      boolean reviewerRecovery = user.hasRole("ADMIN") && applicationService.needsReviewerRecovery(item, reviewer);
      model.addAttribute("reviewerRecovery", reviewerRecovery);
      model.addAttribute("replacementReviewers",
          (canDecide || reviewerRecovery)
              && ("APPROVAL_PENDING".equals(item.getStatus()) || item.getCorrectionReason() != null)
              ? applicationService.replacementReviewers(item, user) : List.of());
      model.addAttribute("reviewerOverride", reviewer);
      model.addAttribute("archivedResults", applicationService.archivedResults(id, user));
      model.addAttribute("canAddInternalNote", canDecide
          || (user.hasRole("STAFF") && Objects.equals(item.getAssigneeId(), user.accountId())));
      model.addAttribute(
          "attachments",
          attachments.findByApplicationIdAndAttachmentTypeOrderByUploadedAtAsc(id, "STUDENT"));
      model.addAttribute("resultAttachments", applicationService.resultAttachments(id, user));
      model.addAttribute(
          "canUploadResult",
          (user.hasRole("STAFF")
                  && "REVIEWING".equals(item.getStatus())
                  && Objects.equals(item.getAssigneeId(), user.accountId()))
              || (canDecide && ("APPROVAL_PENDING".equals(item.getStatus())
                  || ("APPROVED".equals(item.getStatus()) && item.getCorrectionReason() == null))));
      model.addAttribute(
          "events",
          events.findByApplicationIdOrderByCreatedAtAscEventIdAsc(id).stream()
              .filter(e -> !user.hasRole("STUDENT") || !e.isInternal())
              .toList());
      model.addAttribute(
          "editable",
          user.hasRole("STUDENT") && Set.of("DRAFT", "NEEDS_INFO").contains(item.getStatus()));
      model.addAttribute("staffView", !user.hasRole("STUDENT"));
      if (user.hasRole("STUDENT")) {
        temporaryCards.expiresAt(item).ifPresent(expiry -> model.addAttribute("cardExpiresAt", expiry));
      }
      return "portal/application-detail";
    } catch (IllegalArgumentException error) {
      flash.addFlashAttribute("error", error.getMessage());
      return userAccessDenied(request);
    }
  }

  private String userAccessDenied(HttpServletRequest request) {
    return AuthInterceptor.current(request).hasRole("STUDENT")
        ? "redirect:/student/applications" : "redirect:/access-denied";
  }

  @PostMapping("/student/applications/{id}/save")
  public String save(
      @PathVariable long id,
      @RequestParam(defaultValue = "") String purpose,
      @RequestParam(defaultValue = "") String details,
      @RequestParam(defaultValue = "ONLINE") String delivery,
      @RequestParam(defaultValue = "save") String action,
      @RequestParam(required = false) MultipartFile file,
      HttpServletRequest request,
      RedirectAttributes flash) {
    Map<String, String> fields = new LinkedHashMap<>();
    request
        .getParameterMap()
        .forEach(
            (key, values) -> {
              if (key.startsWith("field_") && values.length > 0) fields.put(key, values[0]);
            });
    try {
      applicationService.saveWithAttachment(
          id,
          purpose,
          details,
          delivery,
          "submit".equals(action),
          fields,
          file,
          AuthInterceptor.current(request));
      success(flash);
    } catch (IllegalArgumentException | IOException error) {
      flash.addFlashAttribute("error", error instanceof IOException
          ? "Không đọc được tệp đính kèm. Vui lòng chọn lại tệp và thử lại."
          : error.getMessage());
      if (error instanceof ApplicationService.InvalidApplicationField invalid) {
        flash.addFlashAttribute("invalidApplicationField", invalid.field());
        flash.addFlashAttribute("applicationFieldError", invalid.getMessage());
      }
      flash.addFlashAttribute("oldDelivery", delivery);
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
              ? text.t("Không thể đọc tệp. Thử lại.", "Cannot read the file. Try again.")
              : error.getMessage());
    }
    return "redirect:/student/applications/" + id;
  }

  @GetMapping({"/student/attachments/{id}", "/staff/attachments/{id}", "/admin/attachments/{id}"})
  @ResponseBody
  public ResponseEntity<byte[]> attachment(@PathVariable long id, HttpServletRequest request) {
    try {
      var file =
          attachments.findById(id).orElseThrow(() -> new IllegalArgumentException("Missing"));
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
            .findByStudentIdOrderByUpdatedAtDesc(AuthInterceptor.current(request).accountId())
            .stream()
            .filter(a -> a.getStatus().equals("APPROVED"))
            .toList());
    definitions(model);
    return "portal/documents";
  }

  @PostMapping("/student/applications/{id}/correction")
  public String requestCorrection(@PathVariable long id, @RequestParam String reason,
      HttpServletRequest request, RedirectAttributes flash) {
    try {
      applicationService.requestCorrection(id, reason, AuthInterceptor.current(request));
      flash.addFlashAttribute("success", "Đã gửi yêu cầu đính chính.");
    } catch (IllegalArgumentException error) {
      flash.addFlashAttribute("error", error.getMessage());
    }
    return "redirect:/student/applications/" + id;
  }

  @GetMapping("/student/applications/{id}/temporary-card.png")
  @ResponseBody
  public ResponseEntity<byte[]> temporaryCard(@PathVariable long id, HttpServletRequest request) {
    SessionUser user = AuthInterceptor.current(request);
    if (!user.hasRole("STUDENT")) return ResponseEntity.notFound().build();
    try {
      var item = applicationService.accessible(id, user);
      var expiry = temporaryCards.expiresAt(item).orElse(null);
      var student = accounts.findById(user.accountId()).filter(Account::isActive).orElse(null);
      if (expiry == null || student == null || student.getStudentId() == null) {
        return ResponseEntity.notFound().build();
      }
      String campus = campuses.findById(item.getCampusId()).map(Campus::getName)
          .orElse(item.getCampusId());
      return ResponseEntity.ok().contentType(MediaType.IMAGE_PNG).cacheControl(CacheControl.noStore())
          .body(temporaryCards.render(item, student, campus, expiry));
    } catch (IllegalArgumentException unavailable) {
      return ResponseEntity.notFound().build();
    } catch (IOException unreadable) {
      return ResponseEntity.unprocessableEntity().build();
    }
  }

  @GetMapping("/student/applications/{id}/result")
  public String result(
      @PathVariable long id, HttpServletRequest request, Model model, RedirectAttributes flash) {
    try {
      var item = applicationService.accessible(id, AuthInterceptor.current(request));
      if (!item.getStatus().equals("APPROVED"))
        throw new IllegalArgumentException(
            text.t(
                "Hồ sơ chưa có kết quả được duyệt.", "This application has no approved result."));
      var definition = procedures.findById(item.getProcedureId()).orElseThrow();
      model.addAttribute("item", item);
      model.addAttribute("definition", definition);
      model.addAttribute("issuedFiles", "ONLINE".equals(item.getDelivery()) && definition.isOnlineDeliveryAllowed()
          ? applicationService.resultAttachments(id, AuthInterceptor.current(request)) : List.of());
      model.addAttribute("studentAccount", accounts.findById(item.getStudentId()).orElseThrow());
      model.addAttribute("resultAttribution", applicationService.resultAttribution(item));
      model.addAttribute("resultOffice", ApplicationService.ResultAttribution.OFFICE);
      return "portal/result";
    } catch (IllegalArgumentException e) {
      flash.addFlashAttribute("error", e.getMessage());
      return "redirect:/student/documents";
    }
  }

  @GetMapping("/student/applications/{id}/result.pdf")
  @ResponseBody
  public ResponseEntity<byte[]> downloadResult(@PathVariable long id, HttpServletRequest request) {
    try {
      var item = applicationService.accessible(id, AuthInterceptor.current(request));
      if (!"APPROVED".equals(item.getStatus()) || !"ONLINE".equals(item.getDelivery())
          || !ProcedureDefinition.allowsOnlineDelivery(item.getProcedureId())) {
        return ResponseEntity.notFound().build();
      }
      byte[] pdf =
          pdfService.create(
              item,
              accounts.findById(item.getStudentId()).orElseThrow(),
              procedures.findById(item.getProcedureId()).orElseThrow(),
              applicationService.resultAttribution(item));
      return ResponseEntity.ok()
          .contentType(MediaType.APPLICATION_PDF)
          .cacheControl(CacheControl.noStore())
          .header(
              HttpHeaders.CONTENT_DISPOSITION,
              ContentDisposition.attachment()
                  .filename(item.getDisplayReference() + ".pdf")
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
                      "Chưa thể tạo PDF. Mở kết quả và dùng chức năng In /" + " Lưu thành PDF.",
                      "PDF is unavailable. Open the result and use Print /" + " Save as PDF.")
                  .getBytes(StandardCharsets.UTF_8));
    }
  }

  @GetMapping("/student/service-history")
  public String serviceHistory() {
    return "redirect:/student/applications";
  }

  @GetMapping("/student/appointments")
  public String appointments(
      @RequestParam(required = false) Long changeId, HttpServletRequest request, Model model) {
    var user = AuthInterceptor.current(request);
    var my = appointments.findByStudentIdOrderByCreatedAtDesc(user.accountId()).stream()
        .filter(appointment -> "BOOKED".equals(appointment.getStatus()))
        .toList();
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
            .collect(Collectors.toMap(AppointmentSlot::getSlotId, Function.identity())));
    model.addAttribute(
        "changing",
        changeId == null
            ? null
            : my.stream()
                .filter(a -> a.getAppointmentId().equals(changeId))
                .findFirst()
                .orElse(null));
    return "portal/appointments";
  }

  @PostMapping("/student/appointments")
  public String book(
      @RequestParam Long slotId,
      @RequestParam String topic,
      @RequestParam(defaultValue = "") String note,
      @RequestParam(required = false) Long changeId,
      HttpServletRequest request,
      RedirectAttributes flash) {
    try {
      appointmentService.book(
          slotId, topic, note, "CAMPUS", changeId, AuthInterceptor.current(request));
      success(flash);
    } catch (IllegalArgumentException | org.springframework.dao.DataIntegrityViolationException e) {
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
    notifications.markAllRead(AuthInterceptor.current(request).accountId(), LocalDateTime.now());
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
                && action.matches("/student/(applications/[0-9]+|appointments|enquiries|documents)")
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
            : campuses
                .findById(AuthInterceptor.current(request).campusId())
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
            text.t("Email hoặc số điện thoại không hợp lệ.", "Invalid email or phone number."));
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
                            .contains(q.trim().toLowerCase(Locale.ROOT)))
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
            .collect(Collectors.toMap(ProcedureDefinition::getProcedureId, Function.identity())));
  }

  private void success(RedirectAttributes flash) {
    flash.addFlashAttribute("success", text.t("Đã lưu thay đổi.", "Changes saved."));
  }
}
