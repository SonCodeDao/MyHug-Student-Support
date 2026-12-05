package edu.myhug.controller;

import edu.myhug.repository.AuditLogRepository;
import edu.myhug.repository.CampusRepository;
import edu.myhug.repository.CounterRepository;
import edu.myhug.repository.QueueTicketRepository;
import edu.myhug.repository.SupportCaseRepository;
import edu.myhug.service.QueueService;
import edu.myhug.web.AuthInterceptor;
import edu.myhug.web.SessionUser;

import jakarta.servlet.http.HttpServletRequest;

import lombok.RequiredArgsConstructor;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.LocalDate;

@Controller
@RequestMapping("/ops")
@RequiredArgsConstructor
public class OpsController {
    private final CampusRepository campuses;
    private final CounterRepository counters;
    private final QueueTicketRepository tickets;
    private final SupportCaseRepository cases;
    private final AuditLogRepository auditLogs;
    private final QueueService queueService;

    @GetMapping
    public String dashboard(HttpServletRequest request, Model model) {
        SessionUser user = AuthInterceptor.current(request);
        if (user == null || (user.campusId() == null && !user.hasRole("ADMIN")))
            return "redirect:/access-denied";
        String campusId = user.campusId() == null ? "cs1" : user.campusId();
        var campus = campuses.findById(campusId).orElse(null);
        model.addAttribute("campus", campus);
        model.addAttribute("counters", counters.findByCampus_CampusIdOrderByNameAsc(campusId));
        model.addAttribute("tickets", queueService.todayForStaff(campusId));
        model.addAttribute("rows", queueService.board(campusId));
        model.addAttribute(
                "waitingCount",
                tickets.countByCampus_CampusIdAndQueueDateAndStatus(
                        campusId, LocalDate.now(), "WAITING"));
        model.addAttribute(
                "openCases",
                cases.findByCampus_CampusIdOrderByUpdatedAtDesc(campusId, PageRequest.of(0, 8)));
        model.addAttribute("caseStatus", cases.countCasesByStatusAndCampus(campusId));
        model.addAttribute(
                "auditLogs",
                auditLogs.findByAccount_Campus_CampusIdOrderByCreatedAtDesc(
                        campusId, PageRequest.of(0, 8)));
        return "ops/dashboard";
    }

    @GetMapping("/simulator")
    public String simulator(
            @RequestParam(defaultValue = "12") int waiting,
            @RequestParam(defaultValue = "10") int averageMinutes,
            @RequestParam(defaultValue = "3") int counters,
            @RequestParam(defaultValue = "60") int horizonMinutes,
            Model model) {
        int safeWaiting = Math.max(0, Math.min(waiting, 500));
        int safeMinutes = Math.max(1, Math.min(averageMinutes, 240));
        int safeCounters = Math.max(1, Math.min(counters, 100));
        int safeHorizon = Math.max(1, Math.min(horizonMinutes, 720));
        int projectedWait = (int) Math.ceil((double) safeWaiting * safeMinutes / safeCounters);
        int capacity = safeCounters * safeHorizon / safeMinutes;
        model.addAttribute("waiting", safeWaiting);
        model.addAttribute("averageMinutes", safeMinutes);
        model.addAttribute("counters", safeCounters);
        model.addAttribute("horizonMinutes", safeHorizon);
        model.addAttribute("projectedWait", projectedWait);
        model.addAttribute("capacity", capacity);
        model.addAttribute("remaining", Math.max(0, safeWaiting - capacity));
        model.addAttribute(
                "capacityPercent",
                safeWaiting == 0 ? 100 : Math.min(100, capacity * 100 / safeWaiting));
        return "ops/simulator";
    }
}
