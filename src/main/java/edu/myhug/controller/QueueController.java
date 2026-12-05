package edu.myhug.controller;

import edu.myhug.domain.QueueTicket;
import edu.myhug.dto.QueueTicketForm;
import edu.myhug.dto.TicketLookupForm;
import edu.myhug.repository.CampusRepository;
import edu.myhug.repository.CampusServiceRepository;
import edu.myhug.repository.QueueTicketRepository;
import edu.myhug.service.QrCodeService;
import edu.myhug.service.QueueService;
import edu.myhug.service.TicketLookupRateLimiter;
import edu.myhug.web.AuthInterceptor;
import edu.myhug.web.SessionUser;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

import lombok.RequiredArgsConstructor;

import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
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
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@Controller
@RequestMapping("/queue")
@RequiredArgsConstructor
public class QueueController {
    private final QueueService queueService;
    private final CampusRepository campuses;
    private final CampusServiceRepository services;
    private final QueueTicketRepository tickets;
    private final QrCodeService qrCodes;
    private final TicketLookupRateLimiter lookupRateLimiter;
    private final MessageSource messageSource;

    @GetMapping("/kiosk")
    public String kiosk(
            @RequestParam(required = false) String serviceId,
            @ModelAttribute("form") QueueTicketForm form,
            Model model) {
        if (serviceId != null
                && services.findById(serviceId)
                        .filter(item -> item.isActive() && item.isQueueAvailable())
                        .isPresent()) {
            form.setServiceId(serviceId);
        }
        populate(model);
        return "queue/kiosk";
    }

    @PostMapping("/kiosk")
    public String issue(
            @Valid @ModelAttribute("form") QueueTicketForm form,
            BindingResult binding,
            HttpServletRequest request,
            Model model,
            RedirectAttributes flash) {
        if (binding.hasErrors()) {
            populate(model);
            return "queue/kiosk";
        }
        try {
            SessionUser user = AuthInterceptor.current(request);
            QueueTicket ticket = queueService.issue(form, user);
            return "redirect:/queue/ticket/"
                    + ticket.getTicketId()
                    + "?access="
                    + ticket.getAccessToken();
        } catch (IllegalArgumentException ex) {
            model.addAttribute("formError", ex.getMessage());
            populate(model);
            return "queue/kiosk";
        }
    }

    @GetMapping("/ticket/{id}")
    public String issued(
            @PathVariable long id,
            @RequestParam(required = false) String access,
            HttpServletRequest request,
            Model model,
            RedirectAttributes flash) {
        QueueTicket ticket = tickets.findWithRelationsByTicketId(id).orElse(null);
        if (!queueService.canManageTicket(ticket, access, AuthInterceptor.current(request))) {
            flash.addFlashAttribute("error", "Dùng mã vé và số điện thoại để tra cứu lại vé.");
            return "redirect:/queue/lookup";
        }
        model.addAttribute("ticket", ticket);
        model.addAttribute("ticketAccessToken", access);
        if (access != null && !access.isBlank()) {
            String ticketUrl =
                    ServletUriComponentsBuilder.fromCurrentContextPath()
                            .path("/queue/ticket/{id}")
                            .queryParam("access", access)
                            .buildAndExpand(id)
                            .encode()
                            .toUriString();
            model.addAttribute("ticketUrl", ticketUrl);
            model.addAttribute("ticketQrSvg", qrCodes.renderSvg(ticketUrl));
        }
        model.addAttribute(
                "waitMinutes",
                queueService.board(ticket.getCampus().getCampusId()).stream()
                        .filter(row -> row.number() == ticket.getQueueNumber())
                        .mapToInt(row -> Math.max(0, row.estimatedWaitMinutes()))
                        .findFirst()
                        .orElse(0));
        return "queue/issued";
    }

    @GetMapping("/lookup")
    public String lookupForm(Model model) {
        if (!model.containsAttribute("form")) model.addAttribute("form", new TicketLookupForm());
        return "queue/lookup";
    }

    @PostMapping("/lookup")
    public String lookup(
            @Valid @ModelAttribute("form") TicketLookupForm form,
            BindingResult binding,
            HttpServletRequest request,
            Model model) {
        if (binding.hasErrors()) return "queue/lookup";
        String remoteAddress = request.getRemoteAddr();
        if (!lookupRateLimiter.allowAttempt(remoteAddress)) {
            model.addAttribute(
                    "formError", "Bạn đã thử tra cứu nhiều lần. Vui lòng chờ 15 phút rồi thử lại.");
            return "queue/lookup";
        }
        try {
            var access = queueService.lookupTicket(form.getTicketNumber(), form.getPhone());
            lookupRateLimiter.clear(remoteAddress);
            return "redirect:/queue/ticket/"
                    + access.ticket().getTicketId()
                    + "?access="
                    + access.accessToken();
        } catch (IllegalArgumentException error) {
            model.addAttribute("formError", error.getMessage());
            return "queue/lookup";
        }
    }

    @PostMapping("/ticket/{id}/cancel")
    public String cancel(
            @PathVariable long id,
            @RequestParam(required = false) String access,
            HttpServletRequest request,
            RedirectAttributes flash) {
        SessionUser user = AuthInterceptor.current(request);
        QueueTicket ticket = tickets.findWithRelationsByTicketId(id).orElse(null);
        if (!queueService.canManageTicket(ticket, access, user)) {
            flash.addFlashAttribute("error", "Không xác thực được quyền truy cập vé.");
            return "redirect:/queue/lookup";
        }
        try {
            queueService.cancelTicket(id, access, user);
            flash.addFlashAttribute(
                    "success",
                    messageSource.getMessage(
                            "queue.cancelled", null, LocaleContextHolder.getLocale()));
        } catch (IllegalArgumentException error) {
            flash.addFlashAttribute("error", error.getMessage());
        }
        if (access != null && !access.isBlank()) flash.addAttribute("access", access);
        return "redirect:/queue/ticket/" + id;
    }

    @GetMapping("/board")
    public String board(@RequestParam(defaultValue = "cs1") String campusId, Model model) {
        var campus =
                campuses.findById(campusId)
                        .filter(item -> item.isActive())
                        .orElseGet(() -> campuses.findById("cs1").orElse(null));
        if (campus == null) return "redirect:/";
        model.addAttribute("campus", campus);
        model.addAttribute("campuses", campuses.findByActiveTrueOrderByNameAsc());
        model.addAttribute("rows", queueService.board(campus.getCampusId()));
        return "queue/board";
    }

    private void populate(Model model) {
        model.addAttribute("campuses", campuses.findByActiveTrueOrderByNameAsc());
        model.addAttribute(
                "services", services.findByActiveTrueAndQueueAvailableTrueOrderByNameAsc());
    }
}
