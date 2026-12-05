package edu.myhug.controller;

import edu.myhug.repository.CampusServiceRepository;

import lombok.RequiredArgsConstructor;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
@RequestMapping("/services")
@RequiredArgsConstructor
public class PublicServiceController {
    private static final int PAGE_SIZE = 6;
    private final CampusServiceRepository services;

    @GetMapping
    public String list(
            @RequestParam(defaultValue = "") String keyword,
            @RequestParam(defaultValue = "") String category,
            @RequestParam(defaultValue = "all") String channel,
            @RequestParam(defaultValue = "name") String sort,
            @RequestParam(defaultValue = "0") int page,
            Model model) {
        String safeKeyword =
                keyword.trim().isEmpty()
                        ? null
                        : keyword.trim().substring(0, Math.min(100, keyword.trim().length()));
        String safeCategory = category.isBlank() ? null : category.trim();
        String safeChannel =
                switch (channel) {
                    case "online", "queue" -> channel;
                    default -> "all";
                };
        Sort safeSort =
                switch (sort) {
                    case "duration" ->
                            Sort.by(Sort.Direction.ASC, "averageMinutes").and(Sort.by("name"));
                    case "category" -> Sort.by("category").and(Sort.by("name"));
                    default -> Sort.by("name");
                };
        int safePage = Math.max(0, Math.min(page, 10000));
        Page<edu.myhug.domain.CampusService> result =
                services.searchPublicServices(
                        safeKeyword,
                        safeCategory,
                        safeChannel,
                        PageRequest.of(safePage, PAGE_SIZE, safeSort));
        if (result.getTotalPages() > 0 && safePage >= result.getTotalPages()) {
            safePage = result.getTotalPages() - 1;
            result =
                    services.searchPublicServices(
                            safeKeyword,
                            safeCategory,
                            safeChannel,
                            PageRequest.of(safePage, PAGE_SIZE, safeSort));
        }
        model.addAttribute("servicesPage", result);
        model.addAttribute("categories", services.findActiveCategories());
        model.addAttribute("keyword", keyword.trim());
        model.addAttribute("category", category.trim());
        model.addAttribute("channel", safeChannel);
        model.addAttribute("sort", sort);
        model.addAttribute("pageNumber", safePage);
        model.addAttribute("pageSize", PAGE_SIZE);
        return "services/list";
    }

    @GetMapping("/{serviceId}")
    public String detail(@PathVariable String serviceId, Model model) {
        var service =
                services.findByServiceIdAndActiveTrue(serviceId)
                        .orElseThrow(
                                () ->
                                        new org.springframework.web.server.ResponseStatusException(
                                                org.springframework.http.HttpStatus.NOT_FOUND,
                                                "Không tìm thấy dịch vụ."));
        model.addAttribute("service", service);
        model.addAttribute(
                "related",
                services.findByActiveTrueOrderByCategoryAscNameAsc().stream()
                        .filter(item -> item.getCategory().equals(service.getCategory()))
                        .filter(item -> !item.getServiceId().equals(service.getServiceId()))
                        .limit(3)
                        .toList());
        return "services/detail";
    }
}
