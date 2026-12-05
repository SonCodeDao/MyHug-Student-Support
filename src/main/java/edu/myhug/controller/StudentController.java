package edu.myhug.controller;

import edu.myhug.domain.Campus;
import edu.myhug.domain.CampusService;
import edu.myhug.dto.CaseFeedbackForm;
import edu.myhug.dto.CaseReplyForm;
import edu.myhug.dto.SupportCaseForm;
import edu.myhug.repository.CampusRepository;
import edu.myhug.repository.CampusServiceRepository;
import edu.myhug.repository.FeedbackRepository;
import edu.myhug.repository.NotificationRepository;
import edu.myhug.repository.SupportCaseRepository;
import edu.myhug.service.FeedbackService;
import edu.myhug.service.StudentRestrictionService;
import edu.myhug.service.SupportCaseService;
import edu.myhug.web.AuthInterceptor;
import edu.myhug.web.SessionUser;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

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

import java.time.LocalDateTime;
import java.util.List;

@Controller
@RequestMapping("/student")
@RequiredArgsConstructor
public class StudentController {
    private final SupportCaseRepository cases;
    private final CampusServiceRepository services;
    private final CampusRepository campuses;
    private final NotificationRepository notifications;
    private final SupportCaseService supportCaseService;
    private final StudentRestrictionService studentRestrictions;
    private final FeedbackService feedbackService;
    private final FeedbackRepository feedbacks;
    private final edu.myhug.repository.StudentApplicationRepository applications;
    private final edu.myhug.repository.ProcedureDefinitionRepository procedures;
    private final edu.myhug.repository.StudentAppointmentRepository appointments;
    private final edu.myhug.repository.AppointmentSlotRepository slots;
    private final edu.myhug.campus.service.StudentDayService studentDay;

    @GetMapping
    public String home(HttpServletRequest request, Model model) {
        SessionUser user = AuthInterceptor.current(request);
        var all = applications.findByStudentIdOrderByUpdatedAtDesc(user.accountId());
        try {
            model.addAttribute("day", studentDay.load(user, all));
        } catch (IllegalArgumentException missing) {
            model.addAttribute("academicNotice", missing.getMessage());
        }
        model.addAttribute("applications", all.stream().limit(4).toList());
        model.addAttribute(
                "activeApplications",
                all.stream()
                        .filter(
                                a ->
                                        java.util.Set.of(
                                                        "SUBMITTED",
                                                        "REVIEWING",
                                                        "APPROVAL_PENDING")
                                                .contains(a.getStatus()))
                        .count());
        model.addAttribute(
                "actionCount",
                all.stream()
                        .filter(
                                a ->
                                        java.util.Set.of("DRAFT", "NEEDS_INFO")
                                                .contains(a.getStatus()))
                        .count());
        model.addAttribute(
                "resultsCount", all.stream().filter(a -> a.getStatus().equals("APPROVED")).count());
        model.addAttribute(
                "definitions",
                procedures.findAll().stream()
                        .collect(
                                java.util.stream.Collectors.toMap(
                                        edu.myhug.domain.ProcedureDefinition::getProcedureId,
                                        java.util.function.Function.identity())));
        var slotMap =
                slots.findAll().stream()
                        .collect(
                                java.util.stream.Collectors.toMap(
                                        edu.myhug.domain.AppointmentSlot::getSlotId,
                                        java.util.function.Function.identity()));
        var upcoming =
                appointments.findByStudentIdOrderByCreatedAtDesc(user.accountId()).stream()
                        .filter(
                                a ->
                                        a.getStatus().equals("BOOKED")
                                                && slotMap.get(a.getSlotId())
                                                        .getStartsAt()
                                                        .isAfter(LocalDateTime.now()))
                        .toList();
        model.addAttribute("upcoming", upcoming);
        model.addAttribute("slotMap", slotMap);
        model.addAttribute(
                "notifications",
                notifications
                        .findTop20ByAccount_AccountIdOrderByCreatedAtDesc(user.accountId())
                        .stream()
                        .limit(3)
                        .toList());
        model.addAttribute(
                "unreadCount",
                notifications.countByAccount_AccountIdAndReadAtIsNull(user.accountId()));
        model.addAttribute(
                "campusName", campuses.findById(user.campusId()).map(Campus::getName).orElse("—"));
        return "portal/dashboard";
    }

    @GetMapping("/enquiries")
    public String enquiries(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "false") boolean archive,
            HttpServletRequest request,
            Model model) {
        SessionUser user = AuthInterceptor.current(request);
        model.addAttribute("services", services.findByActiveTrueOrderByCategoryAscNameAsc());
        List<String> statuses =
                archive
                        ? List.of("CLOSED")
                        : List.of(
                                "OPEN",
                                "IN_PROGRESS",
                                "WAITING_STUDENT",
                                "APPROVAL_PENDING",
                                "RESOLVED");
        model.addAttribute(
                "cases",
                cases.findByStudent_AccountIdAndStatusInOrderByUpdatedAtDesc(
                        user.accountId(), statuses, PageRequest.of(Math.max(0, page), 8)));
        model.addAttribute("archive", archive);
        model.addAttribute(
                "activeRestriction", studentRestrictions.activeForStudent(user.accountId()));
        model.addAttribute(
                "notifications",
                notifications.findTop20ByAccount_AccountIdOrderByCreatedAtDesc(user.accountId()));
        model.addAttribute(
                "unreadCount",
                notifications.countByAccount_AccountIdAndReadAtIsNull(user.accountId()));
        return "student/home";
    }

    @GetMapping("/cases/{id}")
    public String caseDetail(
            @PathVariable long id,
            HttpServletRequest request,
            Model model,
            RedirectAttributes flash) {
        try {
            populateCaseDetail(
                    id,
                    AuthInterceptor.current(request),
                    new CaseReplyForm(),
                    new CaseFeedbackForm(),
                    model);
            return "student/case-detail";
        } catch (IllegalArgumentException error) {
            flash.addFlashAttribute("error", "Không tìm thấy yêu cầu của bạn.");
            return "redirect:/student";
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
            try {
                populateCaseDetail(id, user, replyForm, new CaseFeedbackForm(), model);
                return "student/case-detail";
            } catch (IllegalArgumentException error) {
                flash.addFlashAttribute("error", "Không tìm thấy yêu cầu của bạn.");
                return "redirect:/student";
            }
        }
        try {
            supportCaseService.replyAsStudent(id, replyForm.getBody(), user);
            flash.addFlashAttribute("success", "Đã gửi phản hồi cho nhân viên.");
            return "redirect:/student/cases/" + id;
        } catch (IllegalArgumentException error) {
            flash.addFlashAttribute("error", error.getMessage());
            return "redirect:/student/cases/" + id;
        }
    }

    @PostMapping("/cases/{id}/feedback")
    public String rateCase(
            @PathVariable long id,
            @Valid @ModelAttribute("feedbackForm") CaseFeedbackForm form,
            BindingResult binding,
            HttpServletRequest request,
            Model model,
            RedirectAttributes flash) {
        SessionUser user = AuthInterceptor.current(request);
        if (binding.hasErrors()) {
            try {
                populateCaseDetail(id, user, new CaseReplyForm(), form, model);
                return "student/case-detail";
            } catch (IllegalArgumentException error) {
                flash.addFlashAttribute("error", "Không tìm thấy yêu cầu của bạn.");
                return "redirect:/student";
            }
        }
        try {
            feedbackService.submitCaseFeedback(id, form.getRating(), form.getComment(), user);
            flash.addFlashAttribute(
                    "success",
                    form.getRating() <= 2
                            ? "Cảm ơn bạn đã phản hồi. Yêu cầu đã được mở lại để tiếp tục xem xét."
                            : "Cảm ơn bạn đã đánh giá dịch vụ.");
        } catch (IllegalArgumentException error) {
            flash.addFlashAttribute("error", error.getMessage());
        }
        return "redirect:/student/cases/" + id;
    }

    @PostMapping("/notifications/{id}/read")
    public String markNotificationRead(
            @PathVariable long id, HttpServletRequest request, RedirectAttributes flash) {
        SessionUser user = AuthInterceptor.current(request);
        notifications
                .findByNotificationIdAndAccount_AccountId(id, user.accountId())
                .ifPresent(
                        note -> {
                            if (note.getReadAt() == null) {
                                note.setReadAt(LocalDateTime.now());
                                notifications.save(note);
                            }
                        });
        flash.addFlashAttribute("success", "Đã cập nhật thông báo.");
        return "redirect:/student";
    }

    @GetMapping("/cases/new")
    public String newCase(
            @RequestParam(required = false) Long conversationId,
            @RequestParam(required = false) String serviceId,
            @ModelAttribute("form") SupportCaseForm form,
            HttpServletRequest request,
            Model model) {
        SessionUser user = AuthInterceptor.current(request);
        form.setCampusId(user.campusId());
        form.setConversationId(conversationId);
        if (serviceId != null
                && services.findByServiceIdAndActiveTrue(serviceId)
                        .filter(CampusService::isOnlineAvailable)
                        .isPresent()) {
            form.setServiceId(serviceId);
        }
        populateCaseForm(model, user.campusId());
        model.addAttribute(
                "activeRestriction", studentRestrictions.activeForStudent(user.accountId()));
        return "student/case-form";
    }

    @PostMapping("/cases")
    public String createCase(
            @Valid @ModelAttribute("form") SupportCaseForm form,
            BindingResult binding,
            HttpServletRequest request,
            Model model,
            RedirectAttributes redirectAttributes) {
        SessionUser user = AuthInterceptor.current(request);
        if (binding.hasErrors()) {
            populateCaseForm(model, user.campusId());
            model.addAttribute(
                    "activeRestriction", studentRestrictions.activeForStudent(user.accountId()));
            return "student/case-form";
        }
        try {
            var created = supportCaseService.create(form, user, form.getConversationId() != null);
            redirectAttributes.addFlashAttribute(
                    "success", "Đã gửi yêu cầu " + created.getCaseNumber() + ".");
            return "redirect:/student";
        } catch (IllegalArgumentException error) {
            model.addAttribute("formError", error.getMessage());
            populateCaseForm(model, user.campusId());
            model.addAttribute(
                    "activeRestriction", studentRestrictions.activeForStudent(user.accountId()));
            return "student/case-form";
        }
    }

    private void populateCaseForm(Model model, String campusId) {
        List<Campus> activeCampuses = campuses.findByActiveTrueOrderByNameAsc();
        List<CampusService> activeServices =
                services.findByActiveTrueAndOnlineAvailableTrueOrderByNameAsc();
        model.addAttribute("campuses", activeCampuses);
        model.addAttribute("services", activeServices);
        model.addAttribute("selectedCampusId", campusId);
    }

    private void populateCaseDetail(
            long id,
            SessionUser user,
            CaseReplyForm replyForm,
            CaseFeedbackForm feedbackForm,
            Model model) {
        var thread = supportCaseService.threadForStudent(id, user);
        model.addAttribute("supportCase", thread.supportCase());
        model.addAttribute("messages", thread.messages());
        model.addAttribute(
                "timeline",
                supportCaseService.timelineForStudent(thread.supportCase().getCaseId(), user));
        model.addAttribute("replyForm", replyForm);
        model.addAttribute(
                "feedback",
                feedbacks
                        .findBySupportCase_CaseIdAndAccount_AccountId(id, user.accountId())
                        .orElse(null));
        model.addAttribute("feedbackForm", feedbackForm);
    }
}
