package edu.myhug.controller;

import edu.myhug.domain.Account;
import edu.myhug.domain.Campus;
import edu.myhug.domain.CampusService;
import edu.myhug.domain.Counter;
import edu.myhug.domain.KnowledgeArticle;
import edu.myhug.domain.SystemSetting;
import edu.myhug.repository.AccountRepository;
import edu.myhug.repository.AuditLogRepository;
import edu.myhug.repository.CampusRepository;
import edu.myhug.repository.CampusServiceRepository;
import edu.myhug.repository.CounterRepository;
import edu.myhug.repository.KnowledgeArticleRepository;
import edu.myhug.repository.ProcedureDefinitionRepository;
import edu.myhug.repository.SystemSettingRepository;
import edu.myhug.repository.WorkShiftRepository;
import edu.myhug.service.ShiftService;
import edu.myhug.web.AuthInterceptor;
import edu.myhug.web.SessionUser;

import jakarta.servlet.http.HttpServletRequest;

import lombok.RequiredArgsConstructor;

import org.springframework.data.domain.PageRequest;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

@Controller
@RequestMapping("/admin")
@RequiredArgsConstructor
public class AdminController {
    private final CampusRepository campuses;
    private final CampusServiceRepository services;
    private final CounterRepository counters;
    private final AccountRepository accounts;
    private final KnowledgeArticleRepository articles;
    private final ProcedureDefinitionRepository procedures;
    private final AuditLogRepository auditLogs;
    private final SystemSettingRepository settings;
    private final PasswordEncoder passwordEncoder;
    private final WorkShiftRepository staffShifts;
    private final ShiftService shiftService;

    @GetMapping
    public String dashboard(
            @RequestParam(required = false) String editCampusId,
            @RequestParam(required = false) String editServiceId,
            @RequestParam(required = false) String editCounterId,
            @RequestParam(required = false) Long editAccountId,
            Model model) {
        model.addAttribute("campuses", campuses.findAll());
        model.addAttribute("services", services.findAll());
        model.addAttribute("counters", counters.findAllByOrderByNameAsc());
        model.addAttribute("accounts", accounts.findAllByOrderByUsernameAsc());
        model.addAttribute(
                "departments",
                procedures.findAll().stream()
                        .map(p -> p.getDepartment())
                        .filter(java.util.Objects::nonNull)
                        .distinct()
                        .sorted()
                        .toList());
        model.addAttribute(
                "accountFormAction",
                editAccountId == null ? "/admin/accounts" : "/admin/accounts/" + editAccountId);
        model.addAttribute("articles", articles.findAll());
        model.addAttribute("settings", settings.findAll());
        model.addAttribute(
                "auditLogs", auditLogs.findAllByOrderByCreatedAtDesc(PageRequest.of(0, 12)));
        if (editCampusId != null)
            campuses.findById(editCampusId)
                    .ifPresent(item -> model.addAttribute("campusEdit", item));
        if (editServiceId != null)
            services.findById(editServiceId)
                    .ifPresent(item -> model.addAttribute("serviceEdit", item));
        if (editCounterId != null)
            counters.findById(editCounterId)
                    .ifPresent(item -> model.addAttribute("counterEdit", item));
        if (editAccountId != null)
            accounts.findById(editAccountId)
                    .ifPresent(item -> model.addAttribute("accountEdit", item));
        return "admin/dashboard";
    }

    @GetMapping("/shifts")
    public String shifts(Model model) {
        LocalDateTime now = LocalDateTime.now();
        model.addAttribute(
                "shiftStaff",
                accounts.findByRoleInAndActiveTrueOrderByFullNameAsc(
                        List.of("STAFF", "SUPERVISOR")));
        model.addAttribute("campuses", campuses.findByActiveTrueOrderByNameAsc());
        model.addAttribute("counters", counters.findAllByOrderByNameAsc());
        model.addAttribute(
                "staffShifts",
                staffShifts.findTop50ByStatusAndStartsAtGreaterThanEqualOrderByStartsAtAsc(
                        "SCHEDULED", now));
        model.addAttribute(
                "minimumShiftTime",
                now.plusMinutes(5).format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm")));
        return "admin/shifts";
    }

    @PostMapping("/shifts")
    public String scheduleShift(
            @RequestParam Long staffId,
            @RequestParam String campusId,
            @RequestParam(required = false) String counterId,
            @RequestParam @DateTimeFormat(pattern = "yyyy-MM-dd'T'HH:mm") LocalDateTime startsAt,
            @RequestParam @DateTimeFormat(pattern = "yyyy-MM-dd'T'HH:mm") LocalDateTime endsAt,
            @RequestParam(required = false) String notes,
            RedirectAttributes flash) {
        try {
            shiftService.schedule(staffId, campusId, counterId, startsAt, endsAt, notes);
            flash.addFlashAttribute("success", "Đã xếp ca làm việc.");
        } catch (IllegalArgumentException error) {
            flash.addFlashAttribute("error", error.getMessage());
        }
        return "redirect:/admin#shifts";
    }

    @PostMapping("/shifts/{id}/cancel")
    public String cancelShift(
            @org.springframework.web.bind.annotation.PathVariable Long id,
            RedirectAttributes flash) {
        try {
            shiftService.cancel(id);
            flash.addFlashAttribute("success", "Đã hủy ca làm việc.");
        } catch (IllegalArgumentException error) {
            flash.addFlashAttribute("error", error.getMessage());
        }
        return "redirect:/admin#shifts";
    }

    @PostMapping("/campuses")
    public String saveCampus(
            @RequestParam String campusId,
            @RequestParam String name,
            @RequestParam String address,
            @RequestParam(defaultValue = "false") boolean active,
            RedirectAttributes flash) {
        try {
            Campus campus = campuses.findById(campusId.trim()).orElseGet(Campus::new);
            campus.setCampusId(campusId.trim());
            campus.setName(name.trim());
            campus.setAddress(address.trim());
            campus.setActive(active);
            campuses.save(campus);
            flash.addFlashAttribute("success", "Đã lưu cơ sở.");
        } catch (RuntimeException ex) {
            flash.addFlashAttribute(
                    "error", "Không lưu được cơ sở. Kiểm tra mã cơ sở và dữ liệu liên quan.");
        }
        return "redirect:/admin#campuses";
    }

    @PostMapping("/services")
    public String saveService(
            @RequestParam String serviceId,
            @RequestParam String name,
            @RequestParam String category,
            @RequestParam String description,
            @RequestParam short averageMinutes,
            @RequestParam(defaultValue = "false") boolean onlineAvailable,
            @RequestParam(defaultValue = "false") boolean queueAvailable,
            @RequestParam(defaultValue = "false") boolean active,
            RedirectAttributes flash) {
        try {
            CampusService service =
                    services.findById(serviceId.trim()).orElseGet(CampusService::new);
            service.setServiceId(serviceId.trim());
            service.setName(name.trim());
            service.setCategory(category.trim());
            service.setDescription(description.trim());
            service.setAverageMinutes(averageMinutes);
            service.setOnlineAvailable(onlineAvailable);
            service.setQueueAvailable(queueAvailable);
            service.setActive(active);
            services.save(service);
            flash.addFlashAttribute("success", "Đã lưu dịch vụ.");
        } catch (RuntimeException ex) {
            flash.addFlashAttribute(
                    "error",
                    "Không lưu được dịch vụ. Kiểm tra mã và thời lượng từ 1 đến 240 phút.");
        }
        return "redirect:/admin#services";
    }

    @PostMapping("/counters")
    public String saveCounter(
            @RequestParam String counterId,
            @RequestParam String campusId,
            @RequestParam String serviceId,
            @RequestParam String name,
            @RequestParam(defaultValue = "false") boolean open,
            @RequestParam(defaultValue = "false") boolean paused,
            RedirectAttributes flash) {
        try {
            Counter counter = counters.findById(counterId.trim()).orElseGet(Counter::new);
            counter.setCounterId(counterId.trim());
            counter.setCampus(campuses.findById(campusId).orElseThrow());
            counter.setService(services.findById(serviceId).orElseThrow());
            counter.setName(name.trim());
            counter.setOpen(open);
            counter.setPaused(paused);
            counters.save(counter);
            flash.addFlashAttribute("success", "Đã lưu cấu hình quầy.");
        } catch (RuntimeException ex) {
            flash.addFlashAttribute(
                    "error", "Không lưu được quầy. Kiểm tra campus, dịch vụ và mã quầy.");
        }
        return "redirect:/admin#counters";
    }

    @PostMapping("/accounts")
    public String createAccount(
            @RequestParam String username,
            @RequestParam String password,
            @RequestParam String fullName,
            @RequestParam String email,
            @RequestParam String role,
            @RequestParam(required = false) String campusId,
            @RequestParam(required = false) String department,
            @RequestParam(defaultValue = "false") boolean active,
            RedirectAttributes flash) {
        String normalizedRole = role == null ? "" : role.trim().toUpperCase(Locale.ROOT);
        String normalizedUsername = username == null ? "" : username.trim();
        String normalizedName = fullName == null ? "" : fullName.trim();
        String normalizedEmail = email == null ? "" : email.trim();
        if (!List.of("STUDENT", "LECTURER", "STAFF", "SUPERVISOR", "DEPARTMENT_MANAGER", "ADMIN")
                        .contains(normalizedRole)
                || !normalizedUsername.matches("^[A-Za-z0-9._-]{3,50}$")
                || normalizedName.isBlank()
                || normalizedName.length() > 120
                || !normalizedEmail.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")
                || normalizedEmail.length() > 160
                || password == null
                || password.length() < 8
                || password.length() > 72
                || accounts.existsByUsernameIgnoreCase(normalizedUsername)
                || accounts.existsByEmailIgnoreCase(normalizedEmail)) {
            flash.addFlashAttribute(
                    "error",
                    "Không tạo được tài khoản: kiểm tra tên đăng nhập, email, vai trò và mật khẩu"
                            + " từ 8 đến 72 ký tự.");
            return "redirect:/admin#accounts";
        }
        try {
            boolean needsCampus =
                    List.of("STUDENT", "LECTURER", "STAFF", "SUPERVISOR", "DEPARTMENT_MANAGER")
                            .contains(normalizedRole);
            String normalizedDepartment = department == null ? "" : department.trim();
            boolean needsDepartment =
                    List.of("STAFF", "DEPARTMENT_MANAGER").contains(normalizedRole);
            if (needsDepartment
                    && (normalizedDepartment.isBlank()
                            || procedures.findAll().stream()
                                    .noneMatch(
                                            p ->
                                                    p.getDepartment() != null
                                                            && p.getDepartment()
                                                                    .equalsIgnoreCase(
                                                                            normalizedDepartment)))) {
                throw new IllegalArgumentException("Chọn phòng ban đang phụ trách.");
            }
            Campus assignedCampus =
                    campusId == null || campusId.isBlank()
                            ? null
                            : campuses.findById(campusId)
                                    .filter(Campus::isActive)
                                    .orElseThrow(
                                            () ->
                                                    new IllegalArgumentException(
                                                            "Chọn cơ sở đang hoạt động."));
            if (needsCampus && assignedCampus == null) {
                throw new IllegalArgumentException(
                        "Sinh viên, giảng viên, nhân viên, quản lý phòng ban và giám sát cần được"
                                + " gắn cơ sở.");
            }
            Account account = new Account();
            account.setUsername(normalizedUsername);
            account.setPasswordHash(passwordEncoder.encode(password));
            account.setFullName(normalizedName);
            account.setEmail(normalizedEmail);
            account.setRole(normalizedRole);
            account.setActive(active);
            account.setCampus(assignedCampus);
            account.setDepartment(needsDepartment ? normalizedDepartment : null);
            account.setCreatedAt(LocalDateTime.now());
            accounts.save(account);
            flash.addFlashAttribute(
                    "success",
                    "Đã tạo tài khoản. Hãy bàn giao mật khẩu qua kênh nội bộ của trường.");
        } catch (RuntimeException ex) {
            flash.addFlashAttribute(
                    "error",
                    ex.getMessage() == null
                            ? "Không tạo được tài khoản. Kiểm tra dữ liệu nhập."
                            : ex.getMessage());
        }
        return "redirect:/admin#accounts";
    }

    @PostMapping("/accounts/{id}")
    public String updateAccount(
            @org.springframework.web.bind.annotation.PathVariable Long id,
            @RequestParam String fullName,
            @RequestParam String email,
            @RequestParam String role,
            @RequestParam(required = false) String campusId,
            @RequestParam(required = false) String department,
            @RequestParam(required = false) String password,
            @RequestParam(defaultValue = "false") boolean active,
            HttpServletRequest request,
            RedirectAttributes flash) {
        Account account = accounts.findById(id).orElse(null);
        if (account == null) {
            flash.addFlashAttribute("error", "Không tìm thấy tài khoản.");
            return "redirect:/admin#accounts";
        }
        String normalizedRole = role == null ? "" : role.trim().toUpperCase(Locale.ROOT);
        String normalizedName = fullName == null ? "" : fullName.trim();
        String normalizedEmail = email == null ? "" : email.trim();
        SessionUser operator = AuthInterceptor.current(request);
        boolean editingSelf = operator != null && id.equals(operator.accountId());
        if (normalizedName.isBlank()
                || normalizedName.length() > 120
                || !normalizedEmail.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")
                || normalizedEmail.length() > 160
                || !List.of(
                                "STUDENT",
                                "LECTURER",
                                "STAFF",
                                "SUPERVISOR",
                                "DEPARTMENT_MANAGER",
                                "ADMIN")
                        .contains(normalizedRole)
                || (password != null
                        && !password.isBlank()
                        && (password.length() < 8 || password.length() > 72))
                || accounts.existsByEmailIgnoreCaseAndAccountIdNot(normalizedEmail, id)
                || (editingSelf && (!active || !normalizedRole.equalsIgnoreCase(account.getRole())))
                || ("ADMIN".equals(account.getRole())
                        && account.isActive()
                        && (!active || !"ADMIN".equals(normalizedRole))
                        && accounts.countByRoleAndActiveTrue("ADMIN") <= 1)) {
            flash.addFlashAttribute(
                    "error",
                    "Không cập nhật được tài khoản: kiểm tra email, vai trò, mật khẩu và quyền quản"
                            + " trị còn lại.");
            return "redirect:/admin#accounts";
        }
        try {
            if (List.of("STUDENT", "LECTURER", "STAFF", "SUPERVISOR", "DEPARTMENT_MANAGER")
                            .contains(normalizedRole)
                    && (campusId == null || campusId.isBlank())) {
                throw new IllegalArgumentException(
                        "Sinh viên, giảng viên, nhân viên, quản lý phòng ban và giám sát cần được"
                                + " gắn cơ sở.");
            }
            String normalizedDepartment = department == null ? "" : department.trim();
            boolean needsDepartment =
                    List.of("STAFF", "DEPARTMENT_MANAGER").contains(normalizedRole);
            if (needsDepartment
                    && (normalizedDepartment.isBlank()
                            || procedures.findAll().stream()
                                    .noneMatch(
                                            p ->
                                                    p.getDepartment() != null
                                                            && p.getDepartment()
                                                                    .equalsIgnoreCase(
                                                                            normalizedDepartment)))) {
                throw new IllegalArgumentException("Chọn phòng ban đang phụ trách.");
            }
            account.setFullName(normalizedName);
            account.setEmail(normalizedEmail);
            account.setRole(normalizedRole);
            account.setDepartment(needsDepartment ? normalizedDepartment : null);
            account.setActive(active);
            account.setCampus(
                    campusId == null || campusId.isBlank()
                            ? null
                            : campuses.findById(campusId)
                                    .filter(Campus::isActive)
                                    .orElseThrow(
                                            () ->
                                                    new IllegalArgumentException(
                                                            "Chọn cơ sở đang hoạt động.")));
            if (password != null && !password.isBlank())
                account.setPasswordHash(passwordEncoder.encode(password));
            accounts.save(account);
            flash.addFlashAttribute("success", "Đã cập nhật tài khoản.");
        } catch (RuntimeException error) {
            flash.addFlashAttribute("error", error.getMessage());
        }
        return "redirect:/admin#accounts";
    }

    @PostMapping("/accounts/{id}/toggle")
    public String toggleAccount(
            @org.springframework.web.bind.annotation.PathVariable Long id,
            HttpServletRequest request,
            RedirectAttributes flash) {
        Account account = accounts.findById(id).orElse(null);
        if (account == null) {
            flash.addFlashAttribute("error", "Không tìm thấy tài khoản.");
            return "redirect:/admin#accounts";
        }
        SessionUser operator = AuthInterceptor.current(request);
        if (operator != null && id.equals(operator.accountId())) {
            flash.addFlashAttribute("error", "Không thể tự khóa tài khoản đang đăng nhập.");
            return "redirect:/admin#accounts";
        }
        if (account.isActive()
                && "ADMIN".equals(account.getRole())
                && accounts.countByRoleAndActiveTrue("ADMIN") <= 1) {
            flash.addFlashAttribute(
                    "error", "Hệ thống phải còn ít nhất một quản trị viên hoạt động.");
            return "redirect:/admin#accounts";
        }
        account.setActive(!account.isActive());
        accounts.save(account);
        flash.addFlashAttribute("success", "Đã cập nhật trạng thái tài khoản.");
        return "redirect:/admin#accounts";
    }

    @PostMapping("/articles")
    public String publishArticle(
            @RequestParam String slug,
            @RequestParam String title,
            @RequestParam String topic,
            @RequestParam String body,
            @RequestParam String sourceLabel,
            RedirectAttributes flash) {
        try {
            String normalizedSlug = slug.trim().toLowerCase().replaceAll("[^a-z0-9-]", "-");
            if (!normalizedSlug.startsWith("myhug-")) normalizedSlug = "myhug-" + normalizedSlug;
            int version =
                    articles.findFirstBySlugOrderByVersionNoDesc(normalizedSlug)
                            .map(item -> item.getVersionNo() + 1)
                            .orElse(1);
            KnowledgeArticle article = new KnowledgeArticle();
            article.setSlug(normalizedSlug);
            article.setTitle(title.trim());
            article.setTopic(topic.trim());
            article.setBody(body.trim());
            article.setSourceLabel(sourceLabel.trim());
            article.setVersionNo(version);
            article.setEffectiveFrom(LocalDate.now());
            article.setStatus("PUBLISHED");
            article.setUpdatedAt(LocalDateTime.now());
            articles.save(article);
            flash.addFlashAttribute(
                    "success", "Đã xuất bản phiên bản " + version + " của hướng dẫn.");
        } catch (RuntimeException ex) {
            flash.addFlashAttribute(
                    "error", "Không lưu được hướng dẫn. Kiểm tra slug và nội dung.");
        }
        return "redirect:/admin#articles";
    }

    @PostMapping("/settings")
    public String updateSetting(
            @RequestParam String settingKey,
            @RequestParam String settingValue,
            RedirectAttributes flash) {
        try {
            SystemSetting setting =
                    settings.findById(settingKey.trim()).orElseGet(SystemSetting::new);
            setting.setSettingKey(settingKey.trim());
            setting.setSettingValue(settingValue.trim());
            setting.setUpdatedAt(LocalDateTime.now());
            settings.save(setting);
            flash.addFlashAttribute("success", "Đã lưu cấu hình hệ thống.");
        } catch (RuntimeException ex) {
            flash.addFlashAttribute("error", "Không lưu được cấu hình.");
        }
        return "redirect:/admin#settings";
    }
}
