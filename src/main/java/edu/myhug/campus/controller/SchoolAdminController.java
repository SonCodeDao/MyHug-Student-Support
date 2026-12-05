package edu.myhug.campus.controller;

import edu.myhug.campus.SchoolPublicationForm;
import edu.myhug.campus.repository.*;
import edu.myhug.campus.service.SchoolPublicationService;
import edu.myhug.repository.CampusRepository;

import jakarta.validation.Valid;

import lombok.RequiredArgsConstructor;

import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.*;

@Controller
@RequestMapping("/admin/school")
@RequiredArgsConstructor
public class SchoolAdminController {
    private final SchoolPublicationRepository publications;
    private final SchoolPublicationService service;
    private final CampusRepository campuses;
    private final CampusPlaceRepository places;

    @GetMapping
    public String list(@RequestParam(defaultValue = "NEWS") String kind, Model model) {
        if (!Set.of("NEWS", "EVENT", "RESOURCE", "ROADMAP").contains(kind)) kind = "NEWS";
        String selected = kind;
        model.addAttribute("kind", kind);
        model.addAttribute(
                "items",
                publications.findAll().stream()
                        .filter(p -> p.getKind().equals(selected))
                        .sorted(
                                Comparator.comparing(
                                        p -> p.getUpdatedAt(), Comparator.reverseOrder()))
                        .toList());
        return "school/admin-list";
    }

    @GetMapping("/edit")
    public String edit(
            @RequestParam(required = false) Long id,
            @RequestParam(defaultValue = "NEWS") String kind,
            Model model) {
        var form = new SchoolPublicationForm();
        if (id != null) BeanUtils.copyProperties(publications.findById(id).orElseThrow(), form);
        else
            form.setKind(
                    Set.of("NEWS", "EVENT", "RESOURCE", "ROADMAP").contains(kind) ? kind : "NEWS");
        model.addAttribute("form", form);
        context(id, model);
        return "school/admin-edit";
    }

    @PostMapping("/save")
    public String save(
            @RequestParam(required = false) Long id,
            @Valid @ModelAttribute("form") SchoolPublicationForm form,
            BindingResult binding,
            Model model,
            RedirectAttributes flash) {
        if (!binding.hasErrors())
            try {
                service.save(id, form);
                flash.addFlashAttribute(
                        "success", "Đã lưu nội dung và cập nhật nguồn tra cứu của Gemini.");
                return "redirect:/admin/school?kind=" + form.getKind();
            } catch (IllegalArgumentException ex) {
                model.addAttribute("error", ex.getMessage());
            }
        context(id, model);
        return "school/admin-edit";
    }

    private void context(Long id, Model model) {
        model.addAttribute("id", id);
        model.addAttribute("campuses", campuses.findByActiveTrueOrderByNameAsc());
        model.addAttribute("places", places.findAll());
    }
}
