package edu.myhug.controller;

import edu.myhug.repository.CampusRepository;
import edu.myhug.repository.CampusServiceRepository;
import edu.myhug.repository.CounterRepository;
import edu.myhug.repository.KnowledgeArticleRepository;
import edu.myhug.repository.QueueTicketRepository;
import edu.myhug.repository.SupportCaseRepository;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ResponseBody;

import java.time.LocalDate;
import java.util.List;

@Controller
@RequiredArgsConstructor
public class HomeController {
    private final CampusRepository campuses;
    private final CampusServiceRepository services;
    private final CounterRepository counters;
    private final QueueTicketRepository tickets;
    private final SupportCaseRepository cases;
    private final KnowledgeArticleRepository articles;

    @GetMapping({"/", "/home/index"})
    public String home(Model model, jakarta.servlet.http.HttpServletRequest request) {
        var user = edu.myhug.web.AuthInterceptor.current(request);
        if (user != null) {
            if (user.hasRole("STUDENT")) return "redirect:/student";
            if (user.hasRole("ADMIN")) return "redirect:/admin/workspace";
            if (user.hasRole("LECTURER")) return "redirect:/lecturer/schedule";
            return "redirect:/staff/workspace";
        }
        String campusId = "cs1";
        model.addAttribute("campus", campuses.findById(campusId).orElse(null));
        model.addAttribute("services", services.findByActiveTrueOrderByCategoryAscNameAsc());
        model.addAttribute(
                "openCounters",
                counters.findByCampus_CampusIdAndOpenTrueOrderByNameAsc(campusId).stream()
                        .filter(counter -> !counter.isPaused())
                        .count());
        model.addAttribute(
                "waiting",
                tickets.countByCampus_CampusIdAndQueueDateAndStatus(
                        campusId, LocalDate.now(), "WAITING"));
        model.addAttribute(
                "openCases",
                cases.countByCampus_CampusIdAndStatusIn(
                        campusId, List.of("OPEN", "IN_PROGRESS", "WAITING_STUDENT")));
        model.addAttribute(
                "articleCount", articles.findByStatusOrderByTopicAscTitleAsc("PUBLISHED").size());
        return "home";
    }

    @GetMapping({"/home/about", "/about"})
    public String about() {
        return "home/about";
    }

    @GetMapping({"/home/help", "/help"})
    public String help() {
        return "home/help";
    }

    @GetMapping("/health")
    @ResponseBody
    public java.util.Map<String, Object> health() {
        return java.util.Map.of("application", "MyHug", "status", "UP", "data", "simulated");
    }
}
