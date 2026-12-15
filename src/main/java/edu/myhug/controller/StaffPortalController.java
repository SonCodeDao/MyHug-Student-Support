package edu.myhug.controller;

import edu.myhug.domain.*;
import edu.myhug.repository.*;
import edu.myhug.service.*;
import edu.myhug.web.*;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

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
  private final QueueService queueService;
  private final ApplicationEventRepository applicationEvents;
  private final AppointmentService appointmentService;
  private final PortalText text;

  @GetMapping({"/staff/workspace", "/admin/workspace"})
  public String workspace(
      @RequestParam(defaultValue = "") String status,
      @RequestParam(defaultValue = "") String q,
      @RequestParam(defaultValue = "applications") String view,
      @RequestParam(defaultValue = "all") String owner,
      @RequestParam(defaultValue = "") String queue,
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
            .filter(a -> !user.hasRole("STAFF") || applicationService.visibleInStaffInbox(a, user))
            .filter(a -> !manager || applicationService.managerCanView(a, user))
            .toList();
    var accountDirectory = accounts.findAllByOrderByUsernameAsc().stream()
        .collect(Collectors.toMap(Account::getAccountId, Function.identity()));
    var now = LocalDateTime.now();
    var unstaffed = visible.stream()
        .filter(a -> applicationService.hasUnavailableProcessor(a, accountDirectory.get(a.getAssigneeId())))
        .map(StudentApplication::getApplicationId)
        .collect(Collectors.toSet());
    var reviewerRecovery = visible.stream()
        .filter(a -> user.hasRole("ADMIN")
            && applicationService.needsReviewerRecovery(a, accountDirectory.get(a.getReviewerOverrideId())))
        .map(StudentApplication::getApplicationId)
        .collect(Collectors.toSet());
    model.addAttribute("reviewerRecovery", reviewerRecovery);
    var coordination = visible.stream()
        .filter(a -> unstaffed.contains(a.getApplicationId())
            || reviewerRecovery.contains(a.getApplicationId()) || ApplicationService.handoffExpired(a, now))
        .toList();
    model.addAttribute("coordination", manager || user.hasRole("ADMIN") ? coordination : List.of());
    model.addAttribute("unstaffed", unstaffed);
    String selectedQueue = Set.of("mine", "intake", "review", "overdue", "all").contains(queue)
        ? queue : manager ? "review" : user.hasRole("STAFF") ? "intake" : "all";
    model.addAttribute("workQueue", selectedQueue);
    var intakeIds = visible.stream()
        .filter(a -> "SUBMITTED".equals(a.getStatus())
            && (a.getAssigneeId() == null || Objects.equals(a.getAssigneeId(), user.accountId()))
            && !Objects.equals(a.getPendingAssigneeId(), user.accountId()))
        .map(StudentApplication::getApplicationId).collect(Collectors.toSet());
    model.addAttribute("intakeIds", intakeIds);
    var reviewingIds = visible.stream().filter(a -> "REVIEWING".equals(a.getStatus()))
        .map(StudentApplication::getApplicationId).toList();
    var supplemented = reviewingIds.isEmpty() ? Set.<Long>of()
        : applicationEvents.findRecentlySupplemented(reviewingIds);
    model.addAttribute("supplemented", supplemented);
    var decisions = new HashMap<Long, String>();
    if (manager || user.hasRole("ADMIN")) {
      for (var item : visible) {
        if (manager && user.department() != null
            && user.department().equalsIgnoreCase(item.getPendingDepartment())) {
          decisions.put(item.getApplicationId(), "Nhận chuyển phòng");
        } else if (("APPROVAL_PENDING".equals(item.getStatus()) || item.getCorrectionReason() != null)
            && applicationService.canDecide(item, user)) {
          decisions.put(item.getApplicationId(), item.getCorrectionReason() != null ? "Duyệt đính chính"
              : Boolean.TRUE.equals(item.getDecisionRequested()) ? "Cho ý kiến" : "Duyệt kết quả");
        }
      }
    }
    model.addAttribute("decisionTasks", decisions);
    var overdueIds = visible.stream()
        .filter(a -> Set.of("SUBMITTED", "REVIEWING", "APPROVAL_PENDING").contains(a.getStatus())
            && a.getDueAt() != null && a.getDueAt().isBefore(now))
        .map(StudentApplication::getApplicationId).collect(Collectors.toSet());
    model.addAttribute("overdueIds", overdueIds);
    model.addAttribute(
        "items",
        visible.stream()
            .filter(a -> switch (selectedQueue) {
              case "mine" -> ("REVIEWING".equals(a.getStatus())
                      && Objects.equals(a.getAssigneeId(), user.accountId()))
                  || Objects.equals(a.getPendingAssigneeId(), user.accountId());
              case "intake" -> intakeIds.contains(a.getApplicationId());
              case "review" -> decisions.containsKey(a.getApplicationId());
              case "overdue" -> overdueIds.contains(a.getApplicationId());
              default -> true;
            })
            .sorted(Comparator.<StudentApplication>comparingInt(a ->
                  supplemented.contains(a.getApplicationId()) ? 0
                      : overdueIds.contains(a.getApplicationId()) ? 1 : 2)
                .thenComparing(StudentApplication::getDueAt, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(StudentApplication::getApplicationId))
            .filter(a -> status.isBlank() || status.equals(a.getStatus()))
            .filter(
                a ->
                    owner.equals("mine")
                        ? Objects.equals(a.getAssigneeId(), user.accountId())
                        : owner.equals("unassigned") ? a.getAssigneeId() == null : true)
            .filter(
                a ->
                    q.isBlank()
                        || (a.getDisplayReference() + " " + a.getReference() + " " + a.getPurpose())
                            .toLowerCase(Locale.ROOT)
                            .contains(q.trim().toLowerCase(Locale.ROOT)))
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
        "waitingInfo", visible.stream().filter(a -> a.getStatus().equals("NEEDS_INFO")).count());
    model.addAttribute("overdue", overdueIds.size());
    model.addAttribute(
        "definitions",
        procedures.findAll().stream()
            .collect(Collectors.toMap(ProcedureDefinition::getProcedureId, Function.identity())));
    model.addAttribute(
        "accountMap",
        accountDirectory.values().stream()
            .collect(Collectors.toMap(Account::getAccountId, Account::getFullName)));
    var slotMap =
        slots.findAll().stream()
            .collect(Collectors.toMap(AppointmentSlot::getSlotId, Function.identity()));
    model.addAttribute("slotMap", slotMap);
    var bookings = appointments.findAll().stream()
        .filter(a -> AppointmentService.canViewBooking(slotMap.get(a.getSlotId()), user))
        .sorted(Comparator.comparing(StudentAppointment::getCreatedAt).reversed())
        .toList();
    model.addAttribute("bookings", bookings);
    model.addAttribute("recordableAppointments", bookings.stream()
        .filter(a -> "BOOKED".equals(a.getStatus()))
        .filter(a -> AppointmentService.canRecordOutcome(slotMap.get(a.getSlotId()), user))
        .filter(a -> !slotMap.get(a.getSlotId()).getStartsAt().isAfter(now))
        .map(StudentAppointment::getAppointmentId)
        .collect(Collectors.toSet()));
    model.addAttribute("status", status);
    model.addAttribute("q", q);
    model.addAttribute("owner", owner);
    return "portal/workspace";
  }

  @GetMapping("/staff/application-counter")
  public String applicationCounter(
      @RequestParam(defaultValue = "") String procedureId,
      @RequestParam(required = false) Long ticketId, HttpServletRequest request, Model model,
      RedirectAttributes flash) {
    var user = AuthInterceptor.current(request);
    if (!user.hasRole("STAFF")) return "redirect:/access-denied";
    if (ticketId != null) {
      try {
        model.addAttribute("servingVisit", queueService.servingVisit(ticketId, user));
      } catch (IllegalArgumentException error) {
        flash.addFlashAttribute("error", error.getMessage());
        return "redirect:/staff?view=counter#queue-ticket-" + ticketId;
      }
    }
    var offered = procedures.findByActiveTrueOrderByCategoryAscTitleAsc().stream()
        .filter(definition -> user.department() != null
            && user.department().equalsIgnoreCase(definition.getDepartment()))
        .toList();
    var selected = offered.stream().filter(definition -> definition.getProcedureId().equals(procedureId))
        .findFirst().orElse(null);
    model.addAttribute("counterProcedures", offered);
    model.addAttribute("counterProcedure", selected);
    model.addAttribute("counterFields", selected == null ? List.of() : applicationService.fields(selected));
    model.addAttribute("requiresPurpose", selected != null && applicationService.requiresPurpose(selected));
    return "portal/application-counter";
  }

  @PostMapping("/staff/application-counter/lookup")
  public String lookupAtCounter(
      @RequestParam String applicationId, @RequestParam String studentCode,
      @RequestParam(required = false) Long ticketId,
      HttpServletRequest request, RedirectAttributes flash) {
    if (ticketId != null) flash.addAttribute("ticketId", ticketId);
    try {
      verifyVisitStudent(ticketId, studentCode, AuthInterceptor.current(request));
      long id = Long.parseLong(applicationId.strip().toUpperCase(Locale.ROOT).replaceFirst("^HS-", ""));
      if (id <= 0) throw new NumberFormatException();
      var item = applicationService.findAtCounter(id, studentCode, AuthInterceptor.current(request));
      flash.addFlashAttribute("counterReference", item.getDisplayReference());
      flash.addFlashAttribute("counterTitle", procedures.findById(item.getProcedureId())
          .map(ProcedureDefinition::getTitle).orElse(item.getDisplayReference()));
      flash.addFlashAttribute("counterStudent", accounts.findById(item.getStudentId())
          .map(Account::getFullName).orElse(studentCode));
      flash.addFlashAttribute("counterProcessor", item.getAssigneeId() == null ? "Chưa phân công"
          : accounts.findById(item.getAssigneeId()).map(Account::getFullName).orElse("Cần điều phối"));
      flash.addFlashAttribute("counterStatus", item.getDeliveredAt() != null ? "Đã trả tại quầy"
          : item.getCorrectionReason() != null ? "Đang đính chính kết quả"
          : ApplicationService.canDeliverAtCounter(item) ? "Sẵn sàng nhận tại quầy"
          : text.status(item.getStatus()));
      flash.addFlashAttribute("matchedApplicationId", id);
      flash.addFlashAttribute("maySupplement", ApplicationService.canSupplementAtCounter(item));
      flash.addFlashAttribute("mayDeliver", ApplicationService.canDeliverAtCounter(item));
    } catch (NumberFormatException error) {
      flash.addFlashAttribute("error", "Nhập mã hồ sơ dạng HS-123 hoặc 123.");
    } catch (IllegalArgumentException error) {
      flash.addFlashAttribute("error", error.getMessage());
    }
    flash.addFlashAttribute("lookupReference", applicationId);
    flash.addFlashAttribute("lookupStudentCode", studentCode);
    return "redirect:/staff/application-counter";
  }

  @PostMapping("/staff/application-counter/intake")
  public String counterIntake(
      @RequestParam String studentCode, @RequestParam String procedureId,
      @RequestParam(defaultValue = "") String purpose, @RequestParam(defaultValue = "") String details,
      @RequestParam String delivery, @RequestParam(required = false) MultipartFile file,
      @RequestParam(required = false) Long ticketId,
      HttpServletRequest request, RedirectAttributes flash) {
    Map<String, String> fields = new LinkedHashMap<>();
    request.getParameterMap().forEach((key, values) -> {
      if (key.startsWith("field_") && values.length > 0) fields.put(key, values[0]);
    });
    try {
      verifyVisitStudent(ticketId, studentCode, AuthInterceptor.current(request));
      var item = applicationService.receiveAtCounter(
          studentCode, procedureId, purpose, details, delivery, fields, file, AuthInterceptor.current(request));
      if (ticketId != null) {
        flash.addAttribute("ticketId", ticketId);
        flash.addFlashAttribute("success", "Đã tiếp nhận hồ sơ " + item.getDisplayReference() + ".");
        flash.addFlashAttribute("newCounterApplication", item.getApplicationId());
        return "redirect:/staff/application-counter";
      }
      return "redirect:/staff/applications/" + item.getApplicationId();
    } catch (IllegalArgumentException | java.io.IOException error) {
      flash.addFlashAttribute("error", error instanceof java.io.IOException
          ? "Không đọc được tệp. Vui lòng chọn lại." : error.getMessage());
      if (error instanceof ApplicationService.InvalidApplicationField invalid) {
        flash.addFlashAttribute("invalidApplicationField", invalid.field());
        flash.addFlashAttribute("applicationFieldError", invalid.getMessage());
      }
      flash.addFlashAttribute("oldCounterFields", fields);
      flash.addFlashAttribute("oldStudentCode", studentCode);
      flash.addFlashAttribute("oldPurpose", purpose);
      flash.addFlashAttribute("oldDetails", details);
      flash.addFlashAttribute("oldDelivery", delivery);
      flash.addAttribute("procedureId", procedureId);
      if (ticketId != null) flash.addAttribute("ticketId", ticketId);
      return "redirect:/staff/application-counter";
    }
  }

  @PostMapping("/staff/application-counter/update")
  public String counterUpdate(
      @RequestParam long applicationId, @RequestParam String studentCode,
      @RequestParam String action, @RequestParam(required = false) MultipartFile file,
      @RequestParam(required = false) Long ticketId,
      HttpServletRequest request, RedirectAttributes flash) {
    var user = AuthInterceptor.current(request);
    if (ticketId != null) flash.addAttribute("ticketId", ticketId);
    flash.addFlashAttribute("lookupReference", "HS-" + applicationId);
    flash.addFlashAttribute("lookupStudentCode", studentCode);
    try {
      verifyVisitStudent(ticketId, studentCode, user);
      switch (action) {
        case "SUPPLEMENT" -> applicationService.supplementAtCounter(applicationId, studentCode, file, user);
        case "DELIVER" -> applicationService.deliverAtCounter(applicationId, studentCode, user);
        default -> throw new IllegalArgumentException("Thao tác tại quầy không hợp lệ.");
      }
      flash.addFlashAttribute("success", text.t("Đã ghi nhận tại quầy.", "Counter action recorded."));
    } catch (IllegalArgumentException | IOException error) {
      flash.addFlashAttribute("error", error instanceof IOException
          ? text.t("Không đọc được tệp.", "Unable to read the file.") : error.getMessage());
    }
    return "redirect:/staff/application-counter";
  }

  private void verifyVisitStudent(Long ticketId, String studentCode, SessionUser user) {
    if (ticketId != null
        && !queueService.servingVisit(ticketId, user).studentCode().equalsIgnoreCase(studentCode.strip())) {
      throw new IllegalArgumentException("Mã sinh viên không khớp lượt đang phục vụ.");
    }
  }

  @PostMapping({"/staff/applications/{id}/review", "/admin/applications/{id}/review"})
  public String review(
      @PathVariable long id,
      @RequestParam String action,
      @RequestParam(defaultValue = "") String note,
      @RequestParam(required = false) Long expectedVersion,
      HttpServletRequest request,
      RedirectAttributes flash) {
    var user = AuthInterceptor.current(request);
    try {
      if (Set.of("RETURN", "APPROVED", "REJECTED").contains(action) && expectedVersion == null) {
        throw new IllegalArgumentException("Mở lại hồ sơ để xem phiên bản hiện tại trước khi quyết định.");
      }
      applicationService.review(id, action, note, expectedVersion, user);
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
      @RequestParam(defaultValue = "") String reason,
      HttpServletRequest request,
      RedirectAttributes flash) {
    var user = AuthInterceptor.current(request);
    try {
      boolean referral = applicationService.sendToRecipient(id, assigneeId, reason, user);
      flash.addFlashAttribute("success", referral
          ? text.t("Đã gửi hồ sơ đến người cho ý kiến.", "Application sent to the selected reviewer.")
          : text.t("Đã cập nhật phân công. Nếu là bàn giao, người nhận cần xác nhận.",
              "Assignment updated. A handoff requires the recipient to confirm."));
    } catch (IllegalArgumentException e) {
      flash.addFlashAttribute("error", e.getMessage());
    }
    return "redirect:/" + (user.hasRole("ADMIN") ? "admin" : "staff") + "/applications/" + id;
  }

  @PostMapping({"/staff/applications/{id}/routing", "/admin/applications/{id}/routing"})
  public String routeApplication(@PathVariable long id, @RequestParam String action,
      @RequestParam(defaultValue = "") String department, @RequestParam(defaultValue = "") String note,
      @RequestParam Long expectedVersion, HttpServletRequest request, RedirectAttributes flash) {
    var user = AuthInterceptor.current(request);
    try {
      applicationService.routeDepartment(id, action, department, note, expectedVersion, user);
      flash.addFlashAttribute("success", "Đã cập nhật chuyển phòng.");
      if ("DECLINE".equals(action)) return "redirect:/staff/workspace";
    } catch (IllegalArgumentException error) {
      flash.addFlashAttribute("error", error.getMessage());
    }
    return applicationLocation(id, user);
  }

  @PostMapping({"/staff/applications/{id}/recuse", "/admin/applications/{id}/recuse"})
  public String recuse(@PathVariable long id, @RequestParam Long reviewerId, @RequestParam String note,
      @RequestParam Long expectedVersion, HttpServletRequest request, RedirectAttributes flash) {
    var user = AuthInterceptor.current(request);
    try {
      applicationService.recuseReviewer(id, reviewerId, note, expectedVersion, user);
      flash.addFlashAttribute("success", "Đã giao cho người duyệt thay thế.");
      return user.hasRole("ADMIN") ? "redirect:/admin/workspace" : "redirect:/staff/workspace";
    } catch (IllegalArgumentException error) {
      flash.addFlashAttribute("error", error.getMessage());
      return applicationLocation(id, user);
    }
  }

  @PostMapping({"/staff/applications/{id}/correction", "/admin/applications/{id}/correction"})
  public String decideCorrection(@PathVariable long id, @RequestParam Long expectedVersion,
      @RequestParam String action, @RequestParam String note, @RequestParam(required = false) Long replacesId,
      @RequestParam(required = false) MultipartFile file, HttpServletRequest request, RedirectAttributes flash) {
    var user = AuthInterceptor.current(request);
    try {
      if (!Set.of("PUBLISH", "DECLINE").contains(action)) {
        throw new IllegalArgumentException("Thao tác đính chính không hợp lệ.");
      }
      applicationService.decideCorrection(id, expectedVersion, "PUBLISH".equals(action),
          note, replacesId, file, user);
      flash.addFlashAttribute("success", "Đã ghi nhận quyết định đính chính.");
    } catch (IllegalArgumentException | IOException error) {
      flash.addFlashAttribute("error", error instanceof IOException ? "Không đọc được tệp." : error.getMessage());
    }
    return applicationLocation(id, user);
  }

  private String applicationLocation(long id, SessionUser user) {
    return "redirect:/" + (user.hasRole("ADMIN") ? "admin" : "staff") + "/applications/" + id;
  }

  @PostMapping({"/staff/applications/{id}/recover", "/admin/applications/{id}/recover"})
  public String recoverApplication(
      @PathVariable long id, HttpServletRequest request, RedirectAttributes flash) {
    var user = AuthInterceptor.current(request);
    try {
      applicationService.recoverUnstaffed(id, user);
      flash.addFlashAttribute("success", "Đã đưa hồ sơ về hàng chờ của phòng.");
    } catch (IllegalArgumentException error) {
      flash.addFlashAttribute("error", error.getMessage());
    }
    return user.hasRole("ADMIN") ? "redirect:/admin/workspace" : "redirect:/staff/workspace";
  }

  @PostMapping("/staff/applications/{id}/handoff/accept")
  public String acceptApplicationHandoff(
      @PathVariable long id, HttpServletRequest request, RedirectAttributes flash) {
    try {
      applicationService.acceptHandoff(id, AuthInterceptor.current(request));
      flash.addFlashAttribute("success", text.t("Đã nhận bàn giao hồ sơ.", "Handoff accepted."));
    } catch (IllegalArgumentException error) {
      flash.addFlashAttribute("error", error.getMessage());
    }
    return "redirect:/staff/applications/" + id;
  }

  @PostMapping({"/staff/applications/{id}/handoff/cancel", "/admin/applications/{id}/handoff/cancel"})
  public String cancelApplicationHandoff(
      @PathVariable long id, @RequestParam Long recipient,
      HttpServletRequest request, RedirectAttributes flash) {
    var user = AuthInterceptor.current(request);
    String prefix = user.hasRole("ADMIN") ? "/admin" : "/staff";
    try {
      applicationService.cancelHandoff(id, recipient, user);
      flash.addFlashAttribute("success", text.t("Đã hủy lời mời bàn giao.", "Handoff cancelled."));
    } catch (IllegalArgumentException error) {
      flash.addFlashAttribute("error", error.getMessage());
    }
    return "redirect:" + prefix + (Objects.equals(user.accountId(), recipient)
        ? "/workspace" : "/applications/" + id);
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
              "Đã đính kèm tài liệu kết quả. Sinh viên tải được sau khi hồ sơ được" + " duyệt.",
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

  @PostMapping("/staff/appointments/{id}/outcome")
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
        accounts.findByRoleInAndActiveTrueOrderByFullNameAsc(List.of("STAFF", "SUPERVISOR")));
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
      item.setDepartment("Phòng công tác sinh viên");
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

}
