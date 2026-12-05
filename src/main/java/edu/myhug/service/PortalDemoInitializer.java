package edu.myhug.service;

import edu.myhug.domain.*;
import edu.myhug.repository.*;

import lombok.RequiredArgsConstructor;

import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Component
@Order(100)
@RequiredArgsConstructor
public class PortalDemoInitializer implements CommandLineRunner {
    private final ProcedureDefinitionRepository procedures;
    private final AppointmentSlotRepository slots;
    private final AccountRepository accounts;
    private final StudentApplicationRepository applications;
    private final ApplicationEventRepository events;
    private final StudentAppointmentRepository appointments;
    private final KnowledgeArticleRepository articles;
    private final ApplicationAttachmentRepository attachments;
    private final ResultPdfService pdfService;

    @Override
    @Transactional
    public void run(String... args) {
        seed(
                "xac-nhan",
                "Giấy xác nhận sinh viên",
                "Học vụ",
                "Xin xác nhận đang theo học để bổ sung hồ sơ cá nhân hoặc thực hiện thủ tục hành"
                        + " chính.",
                "Ảnh thẻ sinh viên hoặc giấy tờ định danh;Giấy tờ liên quan đến mục đích xác nhận"
                        + " (nếu có)",
                "Phòng đào tạo",
                2);
        seed(
                "cap-lai-the",
                "Cấp lại thẻ sinh viên",
                "Học vụ",
                "Đăng ký cấp lại thẻ bị mất, hỏng hoặc cần điều chỉnh thông tin.",
                "Giấy tờ định danh;Ảnh chân dung rõ mặt",
                "Phòng công tác sinh viên",
                5);
        seed(
                "bao-luu",
                "Bảo lưu kết quả học tập",
                "Học vụ",
                "Gửi đề nghị bảo lưu, thời gian dự kiến và lý do để nhà trường xem xét.",
                "Đơn đề nghị có chữ ký;Giấy tờ chứng minh lý do bảo lưu",
                "Phòng đào tạo",
                7);
        seed(
                "gia-han",
                "Gia hạn đóng học phí",
                "Tài chính",
                "Đề nghị gia hạn và trình bày kế hoạch hoàn thành nghĩa vụ học phí.",
                "Đơn đề nghị gia hạn;Tài liệu liên quan đến hoàn cảnh",
                "Phòng tài chính",
                3);
        seed(
                "phuc-khao",
                "Đề nghị phúc khảo",
                "Khảo thí",
                "Ghi rõ môn học, kỳ thi và nội dung cần kiểm tra lại theo hướng dẫn mô phỏng.",
                "Thông tin kết quả môn học;Đơn đề nghị phúc khảo",
                "Phòng khảo thí",
                5);
        seed(
                "phan-anh",
                "Phản ánh chất lượng dịch vụ",
                "Góp ý",
                "Gửi phản ánh về cơ sở vật chất hoặc trải nghiệm dịch vụ, kèm bằng chứng để xác"
                        + " minh.",
                "Ảnh hoặc tài liệu mô tả sự việc",
                "Phòng công tác sinh viên",
                3);
        fields(
                "xac-nhan",
                "destination|Nơi nhận xác nhận|text|required;copies|Số bản cần"
                        + " cấp|number|required");
        fields(
                "cap-lai-the",
                "reason|Lý do cấp lại thẻ|text|required;lostDate|Ngày mất hoặc phát hiện"
                        + " hỏng|date|required");
        fields(
                "bao-luu",
                "semester|Học kỳ bắt đầu bảo lưu|text|required;returnDate|Ngày dự kiến trở"
                        + " lại|date|required");
        fields(
                "gia-han",
                "semester|Học kỳ đề nghị gia hạn|text|required;amount|Số tiền đề nghị gia hạn"
                    + " (VND)|number|required;paymentDate|Ngày dự kiến thanh toán|date|required");
        fields(
                "phuc-khao",
                "course|Mã và tên môn học|text|required;examDate|Ngày"
                        + " thi|date|required;examClass|Lớp hoặc ca thi|text|required");
        fields(
                "phan-anh",
                "location|Địa điểm hoặc đơn vị liên quan|text|required;incidentDate|Ngày xảy ra sự"
                        + " việc|date|required");
        for (var staff :
                accounts.findByRoleInAndActiveTrueOrderByFullNameAsc(
                        List.of("STAFF", "SUPERVISOR"))) {
            if (staff.getCampus() == null) continue;
            for (int day = 1; day <= 4; day++)
                for (int hour : new int[] {9, 10, 14}) {
                    LocalDateTime start = LocalDate.now().plusDays(day).atTime(hour, 0);
                    if (slots.existsByStaffIdAndStartsAt(staff.getAccountId(), start)) continue;
                    var slot = new AppointmentSlot();
                    slot.setStaffId(staff.getAccountId());
                    slot.setCampusId(staff.getCampus().getCampusId());
                    slot.setAdvisorName(staff.getFullName());
                    slot.setTopic(
                            staff.getRole().equals("SUPERVISOR")
                                    ? "Lộ trình học tập và nghề nghiệp"
                                    : "Thủ tục và hỗ trợ sinh viên");
                    slot.setLocation("Phòng tư vấn · " + staff.getCampus().getName());
                    slot.setStartsAt(start);
                    slot.setEndsAt(start.plusMinutes(30));
                    slot.setActive(true);
                    slots.save(slot);
                }
        }
        seedApplications();
        seedExampleDocuments();
        for (var p : procedures.findAll()) {
            String slug = "thu-tuc-" + p.getProcedureId();
            if (articles.findFirstBySlugOrderByVersionNoDesc(slug).isPresent()) continue;
            var article = new KnowledgeArticle();
            article.setSlug(slug);
            article.setTitle(p.getTitle());
            article.setTopic(p.getCategory());
            article.setBody(
                    p.getDescription()
                            + "\n\nGiấy tờ cần chuẩn bị:\n• "
                            + p.getRequirements().replace(";", "\n• ")
                            + "\n\nĐơn vị tiếp nhận: "
                            + p.getDepartment()
                            + ". Thời gian dự kiến trong bản mô phỏng: "
                            + p.getProcessingDays()
                            + " ngày. Mở Dịch vụ → chọn thủ tục → tạo bản nháp, điền thông tin và"
                            + " đính kèm giấy tờ. Theo dõi mục Hồ sơ để bổ sung hoặc nhận kết"
                            + " quả.");
            article.setSourceLabel("Hướng dẫn thủ tục MyHug · dữ liệu mô phỏng");
            article.setEffectiveFrom(LocalDate.now());
            article.setUpdatedAt(LocalDateTime.now());
            articles.save(article);
        }
    }

    private void seed(
            String id,
            String title,
            String category,
            String description,
            String requirements,
            String department,
            int days) {
        if (procedures.existsById(id)) return;
        var p = new ProcedureDefinition();
        p.setProcedureId(id);
        p.setTitle(title);
        p.setCategory(category);
        p.setDescription(description);
        p.setRequirements(requirements);
        p.setDepartment(department);
        p.setProcessingDays(days);
        p.setActive(true);
        procedures.save(p);
    }

    private void fields(String id, String spec) {
        procedures
                .findById(id)
                .filter(p -> p.getFieldsSpec() == null)
                .ifPresent(
                        p -> {
                            p.setFieldsSpec(spec);
                            procedures.save(p);
                        });
    }

    private void seedApplications() {
        var student = accounts.findByUsernameIgnoreCase("demo.student").orElse(null);
        var academicStaff = accounts.findByUsernameIgnoreCase("demo.staff").orElse(null);
        var affairsStaff =
                accounts.findByUsernameIgnoreCase("demo.staff.affairs").orElse(academicStaff);
        var financeStaff =
                accounts.findByUsernameIgnoreCase("demo.staff.finance").orElse(academicStaff);
        var examStaff = accounts.findByUsernameIgnoreCase("demo.staff.exams").orElse(academicStaff);
        var academicManager = accounts.findByUsernameIgnoreCase("demo.manager").orElse(null);
        var affairsManager =
                accounts.findByUsernameIgnoreCase("demo.manager-affairs").orElse(academicManager);
        var financeManager =
                accounts.findByUsernameIgnoreCase("demo.manager-finance").orElse(academicManager);
        var examManager =
                accounts.findByUsernameIgnoreCase("demo.manager-exams").orElse(academicManager);
        if (student == null
                || academicStaff == null
                || academicManager == null
                || student.getCampus() == null) return;
        var existing = applications.findByStudentIdOrderByUpdatedAtDesc(student.getAccountId());
        sample(
                existing,
                student,
                affairsStaff,
                affairsManager,
                "MH-DEMO-HS-001",
                "cap-lai-the",
                "DRAFT",
                "Đề nghị cấp lại thẻ sinh viên bị hỏng.",
                "Thẻ bị mờ thông tin, cần cấp lại để sử dụng tại thư viện và khi làm thủ tục.",
                "{\"reason\":\"Thẻ bị hỏng\",\"lostDate\":\""
                        + LocalDate.now().minusDays(2)
                        + "\"}",
                null);
        sample(
                existing,
                student,
                financeStaff,
                financeManager,
                "MH-DEMO-HS-002",
                "gia-han",
                "NEEDS_INFO",
                "Đề nghị gia hạn đóng học phí học kỳ hiện tại.",
                "Em đề nghị được gia hạn để hoàn thành nghĩa vụ học phí theo kế hoạch cá nhân. Đây"
                        + " là hồ sơ mô phỏng.",
                "{\"semester\":\"Học kỳ Fall 2026\",\"amount\":\"3000000\",\"paymentDate\":\""
                        + LocalDate.now().plusDays(10)
                        + "\"}",
                "Vui lòng bổ sung đơn đề nghị có chữ ký và giấy tờ liên quan đến hoàn cảnh trước"
                        + " khi nộp lại.");
        sample(
                existing,
                student,
                academicStaff,
                academicManager,
                "MH-DEMO-HS-003",
                "xac-nhan",
                "APPROVED",
                "Xin giấy xác nhận đang theo học để bổ sung hồ sơ thực tập.",
                "Đề nghị cấp một bản xác nhận thông tin sinh viên, nhận trực tuyến. Dữ liệu và kết"
                        + " quả chỉ phục vụ demo.",
                "{\"destination\":\"Đơn vị tiếp nhận thực tập\",\"copies\":\"1\"}",
                "Đã kiểm tra hồ sơ. Xác nhận Nguyễn Minh An, mã SV20260001, đang theo học trong dữ"
                    + " liệu mô phỏng của MyHug. Kết quả này dùng để trình diễn hệ thống và không"
                    + " thay thế giấy tờ do nhà trường cấp.");
        sample(
                existing,
                student,
                examStaff,
                examManager,
                "MH-DEMO-HS-004",
                "phuc-khao",
                "SUBMITTED",
                "Đề nghị phúc khảo kết quả môn lập trình Java.",
                "Em đề nghị kiểm tra lại kết quả bài thi thực hành của học kỳ Fall 2026. Thông tin"
                        + " môn và kết quả là dữ liệu mô phỏng.",
                "{\"course\":\"JAV203 - Lập trình Java\",\"examDate\":\""
                        + LocalDate.now().minusDays(3)
                        + "\",\"examClass\":\"WD2026 - Ca 1\"}",
                null);
        sample(
                existing,
                student,
                academicStaff,
                academicManager,
                "MH-DEMO-HS-005",
                "bao-luu",
                "APPROVAL_PENDING",
                "Đề nghị bảo lưu kết quả học tập trong một học kỳ.",
                "Em đề nghị bảo lưu kết quả học tập trong học kỳ Spring 2027 theo tình huống mô"
                        + " phỏng.",
                "{\"semester\":\"Spring 2027\",\"returnDate\":\""
                        + LocalDate.now().plusMonths(8)
                        + "\"}",
                "Nhân viên đã đối chiếu thông tin và đề xuất chấp thuận. Chờ quản lý phòng đào tạo"
                        + " rà soát quyết định cuối cùng.");
        String note = "Lịch mẫu MyHug: trao đổi về thủ tục và kế hoạch học tập.";
        if (appointments.findByStudentIdOrderByCreatedAtDesc(student.getAccountId()).stream()
                .noneMatch(a -> note.equals(a.getNote()))) {
            slots
                    .findByCampusIdAndActiveTrueAndStartsAtAfterOrderByStartsAtAsc(
                            student.getCampus().getCampusId(), LocalDateTime.now())
                    .stream()
                    .filter(s -> !appointments.existsBySlotIdAndStatus(s.getSlotId(), "BOOKED"))
                    .findFirst()
                    .ifPresent(
                            slot -> {
                                var a = new StudentAppointment();
                                a.setStudentId(student.getAccountId());
                                a.setSlotId(slot.getSlotId());
                                a.setTopic("Tư vấn thủ tục và kế hoạch học tập");
                                a.setNote(note);
                                a.setMode("CAMPUS");
                                a.setStatus("BOOKED");
                                a.setCreatedAt(LocalDateTime.now());
                                appointments.save(a);
                            });
        }
    }

    private void sample(
            List<StudentApplication> existing,
            Account student,
            Account staff,
            Account manager,
            String ref,
            String procedure,
            String status,
            String purpose,
            String details,
            String data,
            String outcome) {
        if (existing.stream().anyMatch(a -> a.getReference().equals(ref))) return;
        var a = new StudentApplication();
        a.setReference(ref);
        a.setStudentId(student.getAccountId());
        a.setCampusId(student.getCampus().getCampusId());
        a.setProcedureId(procedure);
        a.setPurpose(purpose);
        a.setDetails(details);
        a.setFormData(data);
        a.setDelivery("ONLINE");
        a.setStatus(status);
        var now = LocalDateTime.now();
        a.setCreatedAt(now.minusDays(1));
        a.setUpdatedAt(now);
        a.setResultNote(outcome);
        if (!status.equals("DRAFT")) {
            a.setSubmittedAt(now.minusHours(18));
            a.setDueAt(now.plusDays(2));
        }
        if (status.equals("NEEDS_INFO")
                || status.equals("APPROVAL_PENDING")
                || status.equals("APPROVED")) {
            a.setAssigneeId(staff.getAccountId());
            a.setAssignedAt(now.minusHours(17));
        }
        if (status.equals("APPROVED")) {
            a.setDecisionById(manager.getAccountId());
            a.setDecisionAt(now);
        }
        applications.save(a);
        var e = new ApplicationEvent();
        e.setApplicationId(a.getApplicationId());
        e.setActorId(student.getAccountId());
        e.setActorName(student.getFullName());
        e.setAction("DRAFT");
        e.setNote("Đã tạo hồ sơ mẫu để trình diễn quy trình.");
        e.setCreatedAt(a.getCreatedAt());
        events.save(e);
        if (!status.equals("DRAFT")) {
            var submitted = new ApplicationEvent();
            submitted.setApplicationId(a.getApplicationId());
            submitted.setActorId(student.getAccountId());
            submitted.setActorName(student.getFullName());
            submitted.setAction("SUBMITTED");
            submitted.setNote("Sinh viên đã gửi hồ sơ trong hệ thống mô phỏng.");
            submitted.setCreatedAt(now.minusHours(18));
            events.save(submitted);
            if (a.getAssigneeId() != null) {
                var assigned = new ApplicationEvent();
                assigned.setApplicationId(a.getApplicationId());
                assigned.setActorId(manager.getAccountId());
                assigned.setActorName(manager.getFullName());
                assigned.setAction("ASSIGNED");
                assigned.setNote(
                        "Được giao cho "
                                + staff.getFullName()
                                + " · Phân công mô phỏng theo đơn vị phụ trách.");
                assigned.setCreatedAt(now.minusHours(17));
                events.save(assigned);
                var received = new ApplicationEvent();
                received.setApplicationId(a.getApplicationId());
                received.setActorId(staff.getAccountId());
                received.setActorName(staff.getFullName());
                received.setAction("RECEIVED");
                received.setNote("Nhân viên đã tiếp nhận và bắt đầu kiểm tra.");
                received.setCreatedAt(now.minusHours(16));
                events.save(received);
            }
            if (status.equals("APPROVED")) {
                var proposed = new ApplicationEvent();
                proposed.setApplicationId(a.getApplicationId());
                proposed.setActorId(staff.getAccountId());
                proposed.setActorName(staff.getFullName());
                proposed.setAction("APPROVAL_PENDING");
                proposed.setNote("Nhân viên đã trình hồ sơ để giám sát duyệt.");
                proposed.setCreatedAt(now.minusHours(1));
                events.save(proposed);
            }
            if (!status.equals("SUBMITTED")) {
                var next = new ApplicationEvent();
                next.setApplicationId(a.getApplicationId());
                Account actor = status.equals("APPROVED") ? manager : staff;
                next.setActorId(actor.getAccountId());
                next.setActorName(actor.getFullName());
                next.setAction(status);
                next.setNote(
                        outcome == null
                                ? "Hồ sơ đã được tiếp nhận trong hệ thống mô phỏng."
                                : outcome);
                next.setCreatedAt(now);
                events.save(next);
            }
        }
    }

    private void seedExampleDocuments() {
        var student = accounts.findByUsernameIgnoreCase("demo.student").orElse(null);
        if (student == null) return;
        for (var item : applications.findByStudentIdOrderByUpdatedAtDesc(student.getAccountId())) {
            if (!item.getReference().startsWith("MH-DEMO-HS-") || item.getStatus().equals("DRAFT"))
                continue;
            if (events
                    .findByApplicationIdOrderByCreatedAtAscEventIdAsc(item.getApplicationId())
                    .stream()
                    .anyMatch(e -> e.getAction().equals("UPLOAD"))) continue;
            var definition = new ProcedureDefinition();
            definition.setTitle("Tài liệu minh họa hồ sơ sinh viên");
            definition.setDepartment("MyHug · dữ liệu demo");
            var example = new StudentApplication();
            example.setReference(item.getReference() + "-DOC");
            example.setUpdatedAt(item.getCreatedAt());
            example.setPurpose(
                    "Tài liệu minh họa dùng để kiểm tra quy trình đính kèm và xem xét hồ sơ.");
            example.setResultNote(
                    "Các thông tin họ tên, mã sinh viên và nội dung trong tài liệu này đều phục vụ"
                            + " bản demo. Không sử dụng để thực hiện thủ tục thật.");
            try {
                var file = new ApplicationAttachment();
                file.setApplicationId(item.getApplicationId());
                file.setFilename("tai-lieu-minh-hoa-demo.pdf");
                file.setContentType("application/pdf");
                file.setContent(pdfService.create(example, student, definition));
                file.setUploadedAt(item.getCreatedAt().plusMinutes(5));
                attachments.save(file);
                var event = new ApplicationEvent();
                event.setApplicationId(item.getApplicationId());
                event.setActorId(student.getAccountId());
                event.setActorName(student.getFullName());
                event.setAction("UPLOAD");
                event.setNote("Đính kèm tài liệu minh họa hồ sơ demo.");
                event.setCreatedAt(file.getUploadedAt());
                events.save(event);
            } catch (java.io.IOException error) {
                throw new IllegalStateException(
                        "Cannot create the fictional demo attachment. Check the configured PDF"
                                + " font.",
                        error);
            }
        }
    }
}
