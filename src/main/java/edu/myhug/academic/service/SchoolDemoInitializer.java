package edu.myhug.academic.service;

import edu.myhug.academic.domain.*;
import edu.myhug.academic.repository.*;
import edu.myhug.domain.Account;
import edu.myhug.domain.KnowledgeArticle;
import edu.myhug.repository.*;

import lombok.RequiredArgsConstructor;

import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
@Profile("local")
@Order(200)
@RequiredArgsConstructor
public class SchoolDemoInitializer implements CommandLineRunner {
    private final SchoolCatalog catalog;
    private final AcademicProgramRepository programs;
    private final AcademicCourseRepository courses;
    private final AcademicTermRepository terms;
    private final AcademicStudentRepository students;
    private final AcademicEnrollmentRepository enrollments;
    private final AcademicSessionRepository sessions;
    private final AcademicSectionRepository sections;
    private final StudentChargeRepository charges;
    private final AccountRepository accounts;
    private final CampusRepository campuses;
    private final KnowledgeArticleRepository articles;
    private final PasswordEncoder passwords;

    @Override
    @Transactional
    public void run(String... args) {
        seedCatalog();
        seedSections();
        var primary = accounts.findByUsernameIgnoreCase("demo.student").orElseThrow();
        var secondary =
                accounts.findByUsernameIgnoreCase("demo.student2")
                        .orElseGet(
                                () -> {
                                    var account = new Account();
                                    account.setUsername("demo.student2");
                                    account.setFullName("Lê Thảo Vy");
                                    account.setEmail("vy.demo@myhug.example");
                                    account.setStudentId("SV20260002");
                                    account.setBirthYear((short) 2006);
                                    account.setPasswordHash(passwords.encode("student123"));
                                    account.setRole("STUDENT");
                                    account.setCampus(campuses.findById("cs2").orElseThrow());
                                    account.setCreatedAt(LocalDateTime.now());
                                    return accounts.saveAndFlush(account);
                                });
        var programIds = new ArrayList<String>();
        catalog.programs().forEach(p -> programIds.add(p.path("id").asText()));
        var existingStudents =
                students.findAll().stream()
                        .map(AcademicStudent::getStudentCode)
                        .collect(Collectors.toSet());
        String[] surnames = {
            "Nguyễn", "Trần", "Lê", "Phạm", "Hoàng", "Đỗ", "Bùi", "Vũ", "Đặng", "Đinh"
        };
        String[] names = {
            "Minh Anh",
            "Thảo Nguyên",
            "Đức Huy",
            "Ngọc Mai",
            "Quang Dũng",
            "Thu Hà",
            "Hải Nam",
            "Thanh Trúc",
            "Khánh Linh",
            "Gia Bảo",
            "Minh Châu",
            "Anh Tuấn"
        };
        for (int index = 0; index < catalog.studentCount(); index++) {
            String code =
                    index == 0
                            ? primary.getStudentId()
                            : index == 1
                                    ? secondary.getStudentId()
                                    : "SV2026" + String.format("%04d", index + 1);
            if (existingStudents.contains(code)) continue;
            String program = index < 2 ? "WEB" : programIds.get((index - 2) % programIds.size());
            String campus =
                    index < 2
                            ? (index == 0 ? primary : secondary).getCampus().getCampusId()
                            : ((index - 2) / programIds.size()) % 2 == 0 ? "cs1" : "cs2";
            var student = new AcademicStudent();
            student.setStudentCode(code);
            student.setAccountId(
                    index == 0
                            ? primary.getAccountId()
                            : index == 1 ? secondary.getAccountId() : null);
            student.setFullName(
                    index == 0
                            ? primary.getFullName()
                            : index == 1
                                    ? secondary.getFullName()
                                    : surnames[index % surnames.length]
                                            + " "
                                            + names[(index / surnames.length) % names.length]);
            student.setProgramId(program);
            student.setCampusId(campus);
            student.setClassName(program + "26-" + campus.toUpperCase(Locale.ROOT));
            student.setCohort("2026–2030");
            students.save(student);
        }
        students.flush();
        var allStudents =
                students.findAll().stream()
                        .sorted(Comparator.comparing(AcademicStudent::getStudentCode))
                        .toList();
        var courseMap =
                courses.findAll().stream()
                        .collect(
                                Collectors.toMap(
                                        AcademicCourse::getCourseCode, Function.identity()));
        Map<String, List<String>> coreCodes = new HashMap<>();
        catalog.courses()
                .forEach(
                        c -> {
                            if (!c.path("programId").isNull())
                                coreCodes
                                        .computeIfAbsent(
                                                c.path("programId").asText(),
                                                ignored -> new ArrayList<>())
                                        .add(c.path("code").asText());
                        });
        seedEnrollments(allStudents, coreCodes, primary.getStudentId());
        seedCharges(courseMap, primary.getStudentId());
        seedSessions(allStudents, coreCodes);
        seedPolicies();
    }

    private void seedCatalog() {
        catalog.programs()
                .forEach(
                        node -> {
                            String id = node.path("id").asText();
                            if (programs.existsById(id)) return;
                            var item = new AcademicProgram();
                            item.setProgramId(id);
                            item.setName(node.path("name").asText());
                            item.setDepartment(node.path("department").asText());
                            item.setDescription(node.path("description").asText());
                            item.setGraduationCredits(node.path("graduationCredits").asInt());
                            programs.save(item);
                        });
        programs.flush();
        catalog.courses()
                .forEach(
                        node -> {
                            String code = node.path("code").asText();
                            if (courses.existsById(code)) return;
                            var item = new AcademicCourse();
                            item.setCourseCode(code);
                            item.setProgramId(
                                    node.path("programId").isNull()
                                            ? null
                                            : node.path("programId").asText());
                            item.setName(node.path("name").asText());
                            item.setCredits(node.path("credits").asInt());
                            item.setCourseworkWeight(node.path("courseworkWeight").decimalValue());
                            item.setExamWeight(node.path("examWeight").decimalValue());
                            item.setDescription(node.path("description").asText());
                            courses.saveAndFlush(item);
                        });
        // Assign prerequisites after every referenced course exists.
        catalog.courses()
                .forEach(
                        node -> {
                            if (node.path("prerequisite").isNull()) return;
                            var item = courses.findById(node.path("code").asText()).orElseThrow();
                            if (item.getPrerequisiteCode() == null) {
                                item.setPrerequisiteCode(node.path("prerequisite").asText());
                                courses.save(item);
                            }
                        });
        term(
                "2026-SPRING",
                "Xuân 2026",
                LocalDate.of(2026, 1, 5),
                LocalDate.of(2026, 5, 15),
                "CLOSED");
        term(
                "2026-SUMMER",
                "Hè 2026",
                LocalDate.of(2026, 6, 1),
                LocalDate.of(2026, 8, 21),
                "CLOSED");
        term(
                "2026-FALL",
                "Thu 2026",
                LocalDate.of(2026, 9, 7),
                LocalDate.of(2026, 12, 31),
                "CURRENT");
        terms.flush();
        term(
                "2027-SPRING",
                "Xuân 2027",
                LocalDate.of(2027, 1, 4),
                LocalDate.of(2027, 5, 14),
                "REGISTRATION");
        terms.flush();
        term(
                "2027-SUMMER",
                "Hè 2027",
                LocalDate.of(2027, 6, 1),
                LocalDate.of(2027, 8, 20),
                "UPCOMING");
        term(
                "2027-FALL",
                "Thu 2027",
                LocalDate.of(2027, 9, 6),
                LocalDate.of(2027, 12, 31),
                "UPCOMING");
        term(
                "2028-SPRING",
                "Xuân 2028",
                LocalDate.of(2028, 1, 3),
                LocalDate.of(2028, 5, 12),
                "UPCOMING");
        term(
                "2028-SUMMER",
                "Hè 2028",
                LocalDate.of(2028, 5, 29),
                LocalDate.of(2028, 8, 18),
                "UPCOMING");
        term(
                "2028-FALL",
                "Thu 2028",
                LocalDate.of(2028, 9, 4),
                LocalDate.of(2028, 12, 29),
                "UPCOMING");
        term(
                "2029-SPRING",
                "Xuân 2029",
                LocalDate.of(2029, 1, 8),
                LocalDate.of(2029, 5, 18),
                "UPCOMING");
        term(
                "2029-SUMMER",
                "Hè 2029",
                LocalDate.of(2029, 6, 4),
                LocalDate.of(2029, 8, 24),
                "UPCOMING");
        term(
                "2029-FALL",
                "Thu 2029",
                LocalDate.of(2029, 9, 3),
                LocalDate.of(2029, 12, 28),
                "UPCOMING");
        term(
                "2030-SPRING",
                "Xuân 2030",
                LocalDate.of(2030, 1, 7),
                LocalDate.of(2030, 5, 17),
                "UPCOMING");
        terms.flush();
    }

    private void term(String id, String name, LocalDate start, LocalDate end, String status) {
        if (terms.existsById(id)) return;
        var term = new AcademicTerm();
        term.setTermId(id);
        term.setName(name);
        term.setStartsOn(start);
        term.setEndsOn(end);
        term.setStatus(status);
        terms.save(term);
    }

    private void seedEnrollments(
            List<AcademicStudent> profiles, Map<String, List<String>> core, String primary) {
        var existing =
                enrollments.findAll().stream()
                        .collect(
                                Collectors.toMap(
                                        e ->
                                                e.getStudentCode()
                                                        + "|"
                                                        + e.getTermId()
                                                        + "|"
                                                        + e.getCourseCode()
                                                        + "|"
                                                        + e.getAttempt(),
                                        e -> e,
                                        (a, b) -> a));
        existing.values()
                .forEach(
                        item -> {
                            if (syncAttendanceCounts(item)) enrollments.save(item);
                        });
        Set<String> keys = existing.keySet();
        String[] termIds = {"2026-SPRING", "2026-SUMMER", "2026-FALL"};
        for (int index = 0; index < profiles.size(); index++) {
            var profile = profiles.get(index);
            var own = core.get(profile.getProgramId());
            if (own == null) continue;
            var pool =
                    List.of(
                            "GEN101",
                            "ENG101",
                            own.get(0),
                            own.get(1),
                            own.get(2),
                            "ENG102",
                            "LAW101",
                            own.get(3),
                            own.get(4),
                            own.get(5),
                            "MAT101",
                            "STA101",
                            own.get(6),
                            own.get(7),
                            own.get(8));
            for (int number = 0; number < pool.size(); number++) {
                String term = termIds[number / 5], course = pool.get(number);
                String key = profile.getStudentCode() + "|" + term + "|" + course + "|1";
                if (keys.contains(key)) {
                    if (profile.getStudentCode().equals(primary) && number == 13) {
                        var demoRisk = existing.get(key);
                        if ("IN_PROGRESS".equals(demoRisk.getStatus())
                                && demoRisk.getAttendance() != null
                                && demoRisk.getAttendance().compareTo(new BigDecimal("80")) >= 0) {
                            demoRisk.setAttendance(new BigDecimal("76.00"));
                            syncAttendanceCounts(demoRisk);
                            enrollments.save(demoRisk);
                        }
                    }
                    continue;
                }
                var item = new AcademicEnrollment();
                item.setStudentCode(profile.getStudentCode());
                item.setTermId(term);
                item.setCourseCode(course);
                item.setAttempt(1);
                boolean pending = number >= 13;
                item.setStatus(pending ? "IN_PROGRESS" : "COMPLETED");
                item.setCourseworkScore(BigDecimal.valueOf(55 + (index * 3 + number * 7) % 41, 1));
                item.setExamScore(
                        pending ? null : BigDecimal.valueOf(45 + (index * 7 + number * 3) % 51, 1));
                item.setAttendance(BigDecimal.valueOf(85 + (index + number) % 16));
                if (profile.getStudentCode().equals(primary) && number == 13)
                    item.setAttendance(new BigDecimal("76.00"));
                if (number == 8 && index % 12 == 0) item.setExamScore(new BigDecimal("3.0"));
                if (profile.getStudentCode().equals(primary) && number == 8) {
                    item.setCourseworkScore(new BigDecimal("8.0"));
                    item.setExamScore(new BigDecimal("3.0"));
                }
                syncAttendanceCounts(item);
                enrollments.save(item);
            }
            if (index % 12 == 0 || profile.getStudentCode().equals(primary)) {
                String course = own.get(4),
                        key = profile.getStudentCode() + "|2026-FALL|" + course + "|2";
                if (!keys.contains(key)) {
                    var retake = new AcademicEnrollment();
                    retake.setStudentCode(profile.getStudentCode());
                    retake.setTermId("2026-FALL");
                    retake.setCourseCode(course);
                    retake.setAttempt(2);
                    retake.setStatus("COMPLETED");
                    retake.setCourseworkScore(new BigDecimal("8.0"));
                    retake.setExamScore(new BigDecimal("8.0"));
                    retake.setAttendance(new BigDecimal("95"));
                    syncAttendanceCounts(retake);
                    enrollments.save(retake);
                }
            }
        }
        enrollments.flush();
    }

    private boolean syncAttendanceCounts(AcademicEnrollment item) {
        int held = "IN_PROGRESS".equals(item.getStatus()) ? 8 : 15;
        BigDecimal percent =
                item.getAttendance() == null ? BigDecimal.valueOf(100) : item.getAttendance();
        int attended =
                percent.multiply(BigDecimal.valueOf(held))
                        .divide(BigDecimal.valueOf(100), 0, java.math.RoundingMode.HALF_UP)
                        .intValue();
        attended = Math.max(0, Math.min(held, attended));
        BigDecimal actualPercent =
                BigDecimal.valueOf(attended * 100L)
                        .divide(BigDecimal.valueOf(held), 2, java.math.RoundingMode.HALF_UP);
        boolean changed =
                item.getSessionsHeld() != held
                        || item.getSessionsAttended() != attended
                        || item.getSessionsAbsent() != held - attended
                        || item.getAttendance() == null
                        || item.getAttendance().compareTo(actualPercent) != 0;
        item.setSessionsHeld(held);
        item.setSessionsAttended(attended);
        item.setSessionsAbsent(held - attended);
        item.setAttendance(actualPercent);
        return changed;
    }

    private void seedSections() {
        var term = terms.findById("2027-SPRING").orElseThrow();
        for (var course : courses.findAllByOrderByCourseCodeAsc()) {
            int hash = Math.abs(course.getCourseCode().hashCode());
            for (String campus : List.of("cs1", "cs2")) {
                int campusOffset = campus.equals("cs1") ? 0 : 2;
                for (int index = 0; index < 2; index++) {
                    String code =
                            "SP27-"
                                    + course.getCourseCode()
                                    + "-"
                                    + campus.toUpperCase(Locale.ROOT)
                                    + "-"
                                    + (index + 1);
                    if (sections.existsById(code)) continue;
                    int day = 1 + (hash + campusOffset + index * 2) % 5;
                    var section = new AcademicSection();
                    section.setSectionCode(code);
                    section.setCourseCode(course.getCourseCode());
                    section.setTermId(term.getTermId());
                    section.setCampusId(campus);
                    section.setDayOfWeek(day);
                    section.setStartsAt(java.time.LocalTime.of(index == 0 ? 9 : 13, 0));
                    section.setEndsAt(java.time.LocalTime.of(index == 0 ? 11 : 15, 0));
                    section.setRoom((campus.equals("cs1") ? "A" : "B") + (201 + hash % 18));
                    section.setLecturer(
                            List.of(
                                            "ThS. Nguyễn Minh Tâm",
                                            "ThS. Trần Quốc Bảo",
                                            "Cô Lê Thu Hà",
                                            "ThS. Phạm Hoàng Long")
                                    .get(hash % 4));
                    section.setCapacity(28 + hash % 13);
                    section.setActive(true);
                    sections.save(section);
                }
            }
        }
        sections.flush();
    }

    private void seedCharges(Map<String, AcademicCourse> courseMap, String primary) {
        Set<String> existing =
                charges.findAll().stream()
                        .map(c -> c.getStudentCode() + "|" + c.getTermId())
                        .collect(Collectors.toSet());
        Map<String, Integer> registered = new HashMap<>();
        for (var enrollment : enrollments.findAll())
            registered.merge(
                    enrollment.getStudentCode() + "|" + enrollment.getTermId(),
                    courseMap.get(enrollment.getCourseCode()).getCredits(),
                    Integer::sum);
        for (var entry : registered.entrySet()) {
            if (existing.contains(entry.getKey())) continue;
            String[] key = entry.getKey().split("\\|");
            var charge = new StudentCharge();
            charge.setStudentCode(key[0]);
            charge.setTermId(key[1]);
            charge.setDescription("Học phí theo tín chỉ đăng ký – dữ liệu MyHug");
            BigDecimal amount =
                    catalog.tuitionPerCredit().multiply(BigDecimal.valueOf(entry.getValue()));
            charge.setAmount(amount);
            charge.setPaidAmount(
                    key[1].equals(catalog.currentTerm())
                            ? key[0].equals(primary)
                                    ? new BigDecimal("3000000")
                                    : amount.divide(new BigDecimal("2"))
                            : amount);
            charge.setDueOn(
                    key[1].equals("2026-SPRING")
                            ? LocalDate.of(2026, 3, 1)
                            : key[1].equals("2026-SUMMER")
                                    ? LocalDate.of(2026, 7, 1)
                                    : LocalDate.of(2026, 11, 30));
            charges.save(charge);
        }
    }

    private void seedSessions(List<AcademicStudent> profiles, Map<String, List<String>> core) {
        Set<String> existing =
                sessions.findAll().stream()
                        .map(s -> s.getClassName() + "|" + s.getStartsAt())
                        .collect(Collectors.toSet());
        Set<String> classes = new HashSet<>();
        String[] surnames = {"Nguyễn", "Lê", "Trần", "Phạm", "Hoàng", "Vũ", "Đặng", "Bùi"};
        String[] names = {"Minh Khoa", "Hà Anh", "Gia Huy"};
        var programOrder = new ArrayList<>(core.keySet());
        java.util.Collections.sort(programOrder);
        for (var profile : profiles) {
            if (!classes.add(profile.getClassName()) || !core.containsKey(profile.getProgramId()))
                continue;
            for (int week = 0; week < 4; week++)
                for (int day = 0; day < 3; day++) {
                    var start =
                            LocalDate.of(2026, 11, 23)
                                    .plusWeeks(week)
                                    .plusDays(day * 2L)
                                    .atTime(profile.getCampusId().equals("cs1") ? 8 : 13, 0);
                    if (existing.contains(profile.getClassName() + "|" + start)) continue;
                    var session = new AcademicSession();
                    session.setClassName(profile.getClassName());
                    session.setCampusId(profile.getCampusId());
                    session.setTermId(catalog.currentTerm());
                    session.setCourseCode(core.get(profile.getProgramId()).get(6 + day));
                    session.setStartsAt(start);
                    session.setEndsAt(start.plusHours(2));
                    session.setRoom(
                            edu.myhug.campus.service.SchoolDirectoryService.roomForProgram(
                                    profile.getProgramId()));
                    session.setLecturer(
                            "ThS. "
                                    + surnames[programOrder.indexOf(profile.getProgramId())]
                                    + " "
                                    + names[day]);
                    sessions.save(session);
                }
        }
        Account lecturer = accounts.findByUsernameIgnoreCase("demo.lecturer").orElse(null);
        if (lecturer != null) {
            sessions.findAll().stream()
                    .filter(item -> "WEB26-CS1".equals(item.getClassName()))
                    .forEach(
                            item -> {
                                item.setLecturer(lecturer.getFullName());
                                item.setLecturerAccountId(lecturer.getAccountId());
                                sessions.save(item);
                            });
        }
    }

    private void seedPolicies() {
        catalog.policies()
                .forEach(
                        node -> {
                            if (articles.findFirstBySlugOrderByVersionNoDesc(
                                            node.path("slug").asText())
                                    .isPresent()) return;
                            var article = new KnowledgeArticle();
                            article.setSlug(node.path("slug").asText());
                            article.setTitle(node.path("title").asText());
                            article.setTopic(node.path("topic").asText());
                            article.setBody(node.path("body").asText());
                            article.setSourceLabel("MyHug · MH-QC-2026 · quy định giả định");
                            article.setEffectiveFrom(LocalDate.of(2026, 9, 1));
                            article.setUpdatedAt(LocalDateTime.now());
                            articles.save(article);
                        });
        if (articles.findFirstBySlugOrderByVersionNoDesc("myhug-co-so").isEmpty()) {
            var article = new KnowledgeArticle();
            article.setSlug("myhug-co-so");
            article.setTitle("Cơ sở, địa chỉ và nơi tiếp nhận MyHug");
            article.setTopic("Thông tin trường");
            article.setBody(
                    "Các cơ sở giả định của MyHug:\n"
                            + campuses.findByActiveTrueOrderByNameAsc().stream()
                                    .map(
                                            c ->
                                                    c.getName()
                                                            + " ("
                                                            + c.getCampusId()
                                                            + "): "
                                                            + c.getAddress())
                                    .collect(Collectors.joining("\n"))
                            + "\nLịch học và quầy phục vụ được giới hạn theo cơ sở của tài khoản.");
            article.setSourceLabel("MyHug · danh mục cơ sở mô phỏng");
            article.setEffectiveFrom(LocalDate.of(2026, 9, 1));
            article.setUpdatedAt(LocalDateTime.now());
            articles.save(article);
        }
    }
}
