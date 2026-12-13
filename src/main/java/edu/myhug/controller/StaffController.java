package edu.myhug.controller;

import edu.myhug.dto.CaseReplyForm;
import edu.myhug.repository.CampusRepository;
import edu.myhug.repository.CounterRepository;
import edu.myhug.repository.QueueTicketRepository;
import edu.myhug.repository.SupportCaseRepository;
import edu.myhug.service.QueueService;
import edu.myhug.service.StudentRestrictionService;
import edu.myhug.service.SupportCaseService;
import edu.myhug.web.AuthInterceptor;
import edu.myhug.web.SessionUser;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/staff")
@RequiredArgsConstructor
public class StaffController {
  private static final List<String> TIMED_CASE_STATUSES =
      List.of("OPEN", "IN_PROGRESS", "APPROVAL_PENDING");

  private final SupportCaseRepository cases;
  private final QueueTicketRepository tickets;
  private final CounterRepository counters;
  private final CampusRepository campuses;
  private final SupportCaseService supportCaseService;
  private final QueueService queueService;
  private final StudentRestrictionService studentRestrictions;

  @GetMapping
  public String desk(
      @RequestParam(defaultValue = "enquiries") String view,
      @RequestParam(defaultValue = "false") boolean archive,
      HttpServletRequest request,
      Model model) {
    SessionUser user = AuthInterceptor.current(request);
    if (user.campusId() == null && !user.hasRole("ADMIN")) return "redirect:/access-denied";
    if (user.hasRole("DEPARTMENT_MANAGER") && view.equals("counter")) return "redirect:/staff";
    String campusId = user.campusId() == null ? "cs1" : user.campusId();
    model.addAttribute("view", view.equals("counter") ? "counter" : "enquiries");
    List<String> openStatuses = List.of("OPEN", "IN_PROGRESS", "WAITING_STUDENT");
    model.addAttribute(
        "openCaseCount",
        user.hasRole("STAFF")
            ? cases.findVisibleToStaff(campusId, user.accountId(), openStatuses, PageRequest.of(0, 1)).getTotalElements()
            : user.hasRole("DEPARTMENT_MANAGER")
            ? cases.countByCampus_CampusIdAndService_DepartmentIgnoreCaseAndStatusIn(
                campusId, user.department() == null ? "" : user.department(), openStatuses)
            : cases.countByCampus_CampusIdAndStatusIn(campusId, openStatuses));
    model.addAttribute("campus", campuses.findById(campusId).orElse(null));
    List<String> statuses =
        archive
            ? List.of("CLOSED")
            : List.of("OPEN", "IN_PROGRESS", "WAITING_STUDENT", "APPROVAL_PENDING", "RESOLVED");
    model.addAttribute(
        "cases",
        user.hasRole("STAFF")
            ? cases.findVisibleToStaff(campusId, user.accountId(), statuses, PageRequest.of(0, 30))
            : user.hasRole("DEPARTMENT_MANAGER")
            ? cases
                .findByCampus_CampusIdAndService_DepartmentIgnoreCaseAndStatusInOrderByUpdatedAtDesc(
                    campusId,
                    user.department() == null ? "" : user.department(),
                    statuses,
                    PageRequest.of(0, 30))
            : cases.findByCampus_CampusIdAndStatusInOrderByUpdatedAtDesc(
                campusId, statuses, PageRequest.of(0, 30)));
    model.addAttribute("archive", archive);
    model.addAttribute("timedCaseStatuses", TIMED_CASE_STATUSES);
    model.addAttribute("caseListTime", LocalDateTime.now());
    model.addAttribute("tickets", queueService.todayForStaff(campusId));
    model.addAttribute(
        "counters", counters.findByCampus_CampusIdAndOpenTrueOrderByNameAsc(campusId));
    model.addAttribute(
        "waitingCount",
        tickets.countByCampus_CampusIdAndQueueDateAndStatus(
            campusId, java.time.LocalDate.now(), "WAITING"));
    return "staff/desk";
  }

  @GetMapping("/cases/review")
  public String reviewQueue(HttpServletRequest request, Model model) {
    SessionUser user = AuthInterceptor.current(request);
    if (!(user.hasRole("DEPARTMENT_MANAGER")
        || user.hasRole("SUPERVISOR")
        || user.hasRole("ADMIN"))) {
      return "redirect:/access-denied";
    }
    model.addAttribute("reviewCases", supportCaseService.reviewQueue(user));
    model.addAttribute(
        "campus", user.campusId() == null ? null : campuses.findById(user.campusId()).orElse(null));
    return "staff/case-review";
  }

  @PostMapping("/cases/{id}/status")
  public String updateCase(
      @PathVariable long id,
      @RequestParam String status,
      HttpServletRequest request,
      RedirectAttributes flash) {
    try {
      supportCaseService.updateStatus(id, status, AuthInterceptor.current(request));
      flash.addFlashAttribute("success", "Đã cập nhật trạng thái yêu cầu.");
    } catch (IllegalArgumentException error) {
      flash.addFlashAttribute("error", error.getMessage());
    }
    return "redirect:/staff/cases/" + id;
  }

  @PostMapping("/cases/{id}/assign")
  public String assignCase(
      @PathVariable long id,
      @RequestParam Long assigneeId,
      @RequestParam(defaultValue = "") String reason,
      HttpServletRequest request,
      RedirectAttributes flash) {
    try {
      var updated = supportCaseService.assign(id, assigneeId, reason, AuthInterceptor.current(request));
      flash.addFlashAttribute(
          "success",
          updated.getPendingAssignee() == null
              ? "Đã phân công yêu cầu."
              : "Đã gửi bàn giao. Người phụ trách hiện tại vẫn xử lý trong lúc chờ.");
    } catch (IllegalArgumentException error) {
      flash.addFlashAttribute("error", error.getMessage());
    }
    return "redirect:/staff/cases/" + id;
  }

  @PostMapping("/cases/{id}/handoff/accept")
  public String acceptHandoff(
      @PathVariable long id, HttpServletRequest request, RedirectAttributes flash) {
    try {
      supportCaseService.acceptHandoff(id, AuthInterceptor.current(request));
      flash.addFlashAttribute("success", "Bạn đã nhận bàn giao yêu cầu.");
    } catch (IllegalArgumentException error) {
      flash.addFlashAttribute("error", error.getMessage());
    }
    return "redirect:/staff/cases/" + id;
  }

  @PostMapping("/cases/{id}/handoff/cancel")
  public String cancelHandoff(
      @PathVariable long id, HttpServletRequest request, RedirectAttributes flash) {
    try {
      supportCaseService.cancelHandoff(id, AuthInterceptor.current(request));
      flash.addFlashAttribute("success", "Đã thu hồi bàn giao.");
    } catch (IllegalArgumentException error) {
      flash.addFlashAttribute("error", error.getMessage());
    }
    return "redirect:/staff/cases/" + id;
  }

  @PostMapping("/cases/{id}/review")
  public String reviewCase(
      @PathVariable long id,
      @RequestParam String decision,
      @RequestParam(defaultValue = "") String note,
      HttpServletRequest request,
      RedirectAttributes flash) {
    try {
      supportCaseService.reviewResolution(id, decision, note, AuthInterceptor.current(request));
      flash.addFlashAttribute("success", "Đã ghi nhận quyết định duyệt kết quả.");
    } catch (IllegalArgumentException error) {
      flash.addFlashAttribute("error", error.getMessage());
    }
    return "redirect:/staff/cases/" + id;
  }

  @GetMapping("/cases/{id}")
  public String caseDetail(@PathVariable long id, HttpServletRequest request, Model model) {
    try {
      populateCaseDetail(id, AuthInterceptor.current(request), new CaseReplyForm(), model);
      return "staff/case-detail";
    } catch (IllegalArgumentException denied) {
      return "redirect:/access-denied";
    }
  }

  @PostMapping("/cases/{id}/reply")
  public String replyToCase(
      @PathVariable long id,
      @Valid @ModelAttribute("replyForm") CaseReplyForm replyForm,
      BindingResult binding,
      HttpServletRequest request,
      Model model,
      RedirectAttributes flash) {
    SessionUser user = AuthInterceptor.current(request);
    if (binding.hasErrors()) {
      populateCaseDetail(id, user, replyForm, model);
      return "staff/case-detail";
    }
    try {
      supportCaseService.replyAsStaff(id, replyForm.getBody(), user);
      flash.addFlashAttribute("success", "Đã gửi phản hồi cho sinh viên.");
      return "redirect:/staff/cases/" + id;
    } catch (IllegalArgumentException error) {
      flash.addFlashAttribute("error", error.getMessage());
      return "redirect:/staff/cases/" + id;
    }
  }

  @PostMapping("/queue/call-next")
  public String callNext(
      @RequestParam String counterId, HttpServletRequest request, RedirectAttributes flash) {
    SessionUser user = AuthInterceptor.current(request);
    try {
      if (user.campusId() == null && !user.hasRole("ADMIN"))
        throw new IllegalArgumentException("Tài khoản chưa được gắn với cơ sở.");
      var called =
          queueService.callNext(user.campusId() == null ? "cs1" : user.campusId(), counterId);
      flash.addFlashAttribute(
          "success", "Đã gọi lượt số " + called.getQueueNumber() + " đến quầy.");
    } catch (IllegalArgumentException error) {
      flash.addFlashAttribute("error", error.getMessage());
    }
    return "redirect:/staff?view=counter";
  }

  @PostMapping("/queue/{id}/{action}")
  public String queueAction(
      @PathVariable long id,
      @PathVariable String action,
      HttpServletRequest request,
      RedirectAttributes flash) {
    try {
      queueService.transition(id, action, AuthInterceptor.current(request));
      flash.addFlashAttribute("success", "Đã cập nhật lượt tại quầy.");
    } catch (IllegalArgumentException error) {
      flash.addFlashAttribute("error", error.getMessage());
    }
    return "redirect:/staff?view=counter";
  }

  private void populateCaseDetail(long id, SessionUser user, CaseReplyForm replyForm, Model model) {
    var thread = supportCaseService.threadForStaff(id, user);
    model.addAttribute("supportCase", thread.supportCase());
    model.addAttribute("caseTime", LocalDateTime.now());
    model.addAttribute("messages", thread.messages());
    model.addAttribute("timeline", supportCaseService.timelineForStaff(id, user));
    model.addAttribute("replyForm", replyForm);
    model.addAttribute(
        "assignableStaff",
        user.hasRole("SUPERVISOR")
                || user.hasRole("ADMIN")
                || (user.hasRole("STAFF")
                    && thread.supportCase().getAssignee() != null
                    && thread.supportCase().getAssignee().getAccountId().equals(user.accountId()))
            ? supportCaseService.assignableStaff(id, user)
            : List.of());
    boolean canManageRestrictions = studentRestrictions.canManageCase(thread.supportCase(), user);
    model.addAttribute("canManageRestrictions", canManageRestrictions);
    model.addAttribute(
        "activeRestriction",
        canManageRestrictions
            ? studentRestrictions.activeForStudent(thread.supportCase().getStudent().getAccountId())
            : null);
  }
}
