package edu.myhug.campus.controller;

import edu.myhug.campus.domain.*;
import edu.myhug.campus.repository.*;
import edu.myhug.campus.service.*;
import edu.myhug.repository.CampusRepository;
import edu.myhug.service.ResultPdfService;
import edu.myhug.web.*;

import jakarta.servlet.http.HttpServletRequest;

import lombok.RequiredArgsConstructor;

import org.springframework.http.*;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.nio.charset.StandardCharsets;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Controller
@RequiredArgsConstructor
public class UniversityController {
    private final SchoolPublicationService service;
    private final SchoolPublicationRepository publications;
    private final SchoolDirectoryService directory;
    private final CampusRepository campuses;
    private final ResultPdfService pdf;
    private static final Map<String, String> KINDS =
            Map.of(
                    "news",
                    "NEWS",
                    "events",
                    "EVENT",
                    "resources",
                    "RESOURCE",
                    "roadmap",
                    "ROADMAP");

    @GetMapping("/university")
    public String home(Model model) {
        context(model, "home");
        model.addAttribute("news", service.list("NEWS", "", "", "").stream().limit(3).toList());
        model.addAttribute(
                "events",
                service.list("EVENT", "", "", "").stream()
                        .filter(p -> p.getEndsAt().isAfter(LocalDateTime.now()))
                        .limit(3)
                        .toList());
        return "school/home";
    }

    @GetMapping("/university/{section:news|events|resources|roadmap}")
    public String listing(
            @PathVariable String section,
            @RequestParam(defaultValue = "") String q,
            @RequestParam(defaultValue = "") String category,
            @RequestParam(defaultValue = "") String campus,
            @RequestParam(defaultValue = "") String format,
            HttpServletRequest request,
            Model model) {
        context(model, section);
        String kind = KINDS.get(section);
        var all = service.list(kind, "", "", "");
        var results =
                service.list(kind, q, category, campus).stream()
                        .filter(p -> format.isBlank() || format.equals(p.getFormat()))
                        .toList();
        model.addAttribute("items", results);
        model.addAttribute(
                "categories",
                all.stream().map(SchoolPublication::getCategory).distinct().sorted().toList());
        model.addAttribute("q", q);
        model.addAttribute("category", category);
        model.addAttribute("campus", campus);
        model.addAttribute("format", format);
        model.addAttribute("myEvents", service.myEvents(AuthInterceptor.current(request)));
        return "school/list";
    }

    @GetMapping("/university/read/{slug}")
    public String detail(@PathVariable String slug, HttpServletRequest request, Model model) {
        var item = service.published(slug);
        context(model, section(item.getKind()));
        model.addAttribute("item", item);
        model.addAttribute(
                "registered",
                service.registered(item.getPublicationId(), AuthInterceptor.current(request)));
        model.addAttribute("usedSeats", service.seats(item.getPublicationId()));
        model.addAttribute(
                "openRegistration",
                item.getDeadline() != null
                        && item.getDeadline().isAfter(LocalDateTime.now())
                        && item.getStartsAt().isAfter(LocalDateTime.now()));
        model.addAttribute(
                "canCancel",
                item.getStartsAt() != null && item.getStartsAt().isAfter(LocalDateTime.now()));
        if (item.getPlaceId() != null)
            model.addAttribute(
                    "location",
                    directory.places(item.getCampusId()).stream()
                            .filter(p -> p.getPlaceId().equals(item.getPlaceId()))
                            .findFirst()
                            .orElse(null));
        return "school/detail";
    }

    @PostMapping("/student/school/events/{id}/{action:register|cancel}")
    public String event(
            @PathVariable Long id,
            @PathVariable String action,
            HttpServletRequest request,
            RedirectAttributes flash) {
        var item =
                publications
                        .findById(id)
                        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        try {
            if (action.equals("register")) service.register(id, AuthInterceptor.current(request));
            else service.cancel(id, AuthInterceptor.current(request));
            flash.addFlashAttribute(
                    "success",
                    action.equals("register")
                            ? "Đã giữ chỗ cho bạn. Xem thời gian và địa điểm bên dưới."
                            : "Đã hủy chỗ đăng ký của bạn.");
        } catch (IllegalArgumentException ex) {
            flash.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/university/read/" + item.getSlug();
    }

    @GetMapping("/university/map")
    public String map(
            @RequestParam(defaultValue = "") String campus,
            @RequestParam(defaultValue = "") String place,
            @RequestParam(defaultValue = "") String room,
            @RequestParam(defaultValue = "") String q,
            HttpServletRequest request,
            Model model) {
        if (campus.isBlank()) {
            var user = AuthInterceptor.current(request);
            campus = user != null && user.campusId() != null ? user.campusId() : "cs1";
        }
        var selectedCampus =
                campuses.findById(campus)
                        .filter(c -> c.isActive())
                        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        context(model, "map");
        var places = directory.places(campus);
        var rooms = directory.rooms(campus);
        String selectedPlace = place;
        if (!room.isBlank())
            selectedPlace =
                    rooms.stream()
                            .filter(r -> r.getCode().equalsIgnoreCase(room))
                            .map(CampusRoom::getPlaceId)
                            .findFirst()
                            .orElse("");
        String chosen = selectedPlace;
        String query = edu.myhug.academic.service.SchoolQuestionPolicy.normalize(q);
        var matches =
                places.stream()
                        .filter(
                                p ->
                                        query.isBlank()
                                                || edu.myhug.academic.service.SchoolQuestionPolicy
                                                        .normalize(
                                                                p.getName()
                                                                        + " "
                                                                        + p.getCode()
                                                                        + " "
                                                                        + p.getDescription())
                                                        .contains(query)
                                                || rooms.stream()
                                                        .anyMatch(
                                                                campusRoom ->
                                                                        matchesRoom(
                                                                                campusRoom,
                                                                                p.getPlaceId(),
                                                                                query)))
                        .toList();
        boolean missing =
                !room.isBlank()
                        && rooms.stream().noneMatch(r -> r.getCode().equalsIgnoreCase(room));
        model.addAttribute("selectedCampus", selectedCampus);
        model.addAttribute("places", places);
        model.addAttribute("matches", matches);
        model.addAttribute(
                "selected",
                missing
                        ? null
                        : places.stream()
                                .filter(p -> p.getPlaceId().equals(chosen))
                                .findFirst()
                                .orElse(matches.isEmpty() ? null : matches.get(0)));
        model.addAttribute("roomMissing", missing);
        model.addAttribute("rooms", rooms);
        model.addAttribute("room", room);
        model.addAttribute("q", q);
        return "school/map";
    }

    @GetMapping("/university/resources/{slug}/download")
    public ResponseEntity<byte[]> download(@PathVariable String slug) throws java.io.IOException {
        var item = service.published(slug);
        if (!item.getKind().equals("RESOURCE") || !"PDF".equals(item.getFormat()))
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=MyHug-" + item.getSlug() + ".pdf")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdf.createLearningDocument(item.getTitle(), item.getOwner(), item.getBody()));
    }

    @GetMapping(
            value = "/university/events/{slug}/calendar.ics",
            produces = "text/calendar;charset=UTF-8")
    public ResponseEntity<byte[]> calendar(@PathVariable String slug) {
        var item = service.published(slug);
        if (!item.getKind().equals("EVENT"))
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        String location =
                campuses.findById(item.getCampusId())
                        .map(c -> c.getName() + " · " + c.getAddress())
                        .orElse("");
        String content =
                String.join(
                        "\r\n",
                        "BEGIN:VCALENDAR",
                        "VERSION:2.0",
                        "PRODID:-//MyHug//Campus Events//VI",
                        "BEGIN:VEVENT",
                        "UID:myhug-event-" + item.getPublicationId() + "@myhug.example",
                        "DTSTAMP:" + utc(LocalDateTime.now()),
                        "DTSTART:" + utc(item.getStartsAt()),
                        "DTEND:" + utc(item.getEndsAt()),
                        "SUMMARY:" + ics(item.getTitle()),
                        "LOCATION:" + ics(location),
                        "DESCRIPTION:"
                                + ics(item.getSummary() + " · Sự kiện trường giả định MyHug."),
                        "END:VEVENT",
                        "END:VCALENDAR",
                        "");
        return ResponseEntity.ok()
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=" + item.getSlug() + ".ics")
                .body(content.getBytes(StandardCharsets.UTF_8));
    }

    private String utc(LocalDateTime time) {
        return time.atZone(ZoneId.of("Asia/Bangkok"))
                .withZoneSameInstant(ZoneOffset.UTC)
                .format(DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'"));
    }

    private String ics(String value) {
        return value.replace("\\", "\\\\")
                .replace(";", "\\;")
                .replace(",", "\\,")
                .replace("\r", "")
                .replace("\n", "\\n");
    }

    private String section(String kind) {
        return switch (kind) {
            case "EVENT" -> "events";
            case "RESOURCE" -> "resources";
            case "ROADMAP" -> "roadmap";
            default -> "news";
        };
    }

    private boolean matchesRoom(CampusRoom room, String placeId, String query) {
        return room.getPlaceId().equals(placeId)
                && normalizeRoomCode(room.getCode()).contains(normalizeRoomCode(query));
    }

    private String normalizeRoomCode(String value) {
        return value.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    private void context(Model model, String section) {
        model.addAttribute("section", section);
        model.addAttribute("campuses", campuses.findByActiveTrueOrderByNameAsc());
        model.addAttribute(
                "campusNames",
                campuses.findAll().stream()
                        .collect(
                                java.util.stream.Collectors.toMap(
                                        c -> c.getCampusId(), c -> c.getName())));
    }
}
