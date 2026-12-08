package edu.myhug.service;

import com.fasterxml.jackson.databind.ObjectMapper;

import edu.myhug.domain.*;
import edu.myhug.repository.*;
import edu.myhug.web.PortalText;
import edu.myhug.web.SessionUser;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ApplicationService {
    private final StudentApplicationRepository applications;
    private final ProcedureDefinitionRepository procedures;
    private final ApplicationAttachmentRepository attachments;
    private final ApplicationEventRepository events;
    private final AccountRepository accounts;
    private final NotificationRepository notifications;
    private final PortalText text;
    private final ObjectMapper objectMapper;
    private final StudentEmailNotificationService studentEmails;
    private static final Set<String> EDITABLE = Set.of("DRAFT", "NEEDS_INFO");

    @Transactional
    public StudentApplication draft(String procedureId, SessionUser user) {
        require(
                user.hasRole("STUDENT"),
                "Chỉ sinh viên được tạo hồ sơ.",
                "Only students can create applications.");
        accounts.lockByAccountId(user.accountId())
                .orElseThrow(() -> new IllegalArgumentException("Tài khoản không tồn tại."));
        ProcedureDefinition procedure = procedure(procedureId);
        require(
                user.campusId() != null,
                "Tài khoản chưa được gắn cơ sở.",
                "Your account has no campus.");
        var existing =
                applications.findByStudentIdOrderByUpdatedAtDesc(user.accountId()).stream()
                        .filter(
                                a ->
                                        a.getProcedureId().equals(procedureId)
                                                && a.getStatus().equals("DRAFT"))
                        .findFirst();
        if (existing.isPresent()) return existing.get();
        var item = new StudentApplication();
        item.setReference(
                "HS-"
                        + LocalDateTime.now().getYear()
                        + "-"
                        + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        item.setStudentId(user.accountId());
        item.setCampusId(user.campusId());
        item.setProcedureId(procedure.getProcedureId());
        item.setPurpose("");
        item.setDetails("");
        item.setDelivery("ONLINE");
        item.setStatus("DRAFT");
        item.setCreatedAt(LocalDateTime.now());
        item.setUpdatedAt(item.getCreatedAt());
        applications.save(item);
        event(item, user, "DRAFT", text.t("Đã tạo bản nháp.", "Draft created."), false);
        return item;
    }

    @Transactional(readOnly = true)
    public ProcedureDefinition procedure(String id) {
        return procedures
                .findById(id)
                .filter(ProcedureDefinition::isActive)
                .orElseThrow(
                        () ->
                                new IllegalArgumentException(
                                        text.t(
                                                "Thủ tục không còn tiếp nhận.",
                                                "This procedure is not available.")));
    }

    @Transactional(readOnly = true)
    public StudentApplication accessible(long id, SessionUser user) {
        var item =
                applications
                        .findById(id)
                        .orElseThrow(
                                () ->
                                        new IllegalArgumentException(
                                                text.t(
                                                        "Không tìm thấy hồ sơ.",
                                                        "Application not found.")));
        boolean student = user.hasRole("STUDENT") && item.getStudentId().equals(user.accountId());
        boolean sameCampus = item.getCampusId().equals(user.campusId());
        boolean staff = (user.hasRole("STAFF") || user.hasRole("SUPERVISOR")) && sameCampus;
        boolean departmentManager =
                user.hasRole("DEPARTMENT_MANAGER")
                        && sameCampus
                        && user.department() != null
                        && procedures
                                .findById(item.getProcedureId())
                                .map(
                                        p ->
                                                p.getDepartment() != null
                                                        && p.getDepartment()
                                                                .equalsIgnoreCase(
                                                                        user.department()))
                                .orElse(false);
        require(
                student || staff || departmentManager || user.hasRole("ADMIN"),
                "Bạn không có quyền xem hồ sơ này.",
                "You cannot access this application.");
        return item;
    }

    @Transactional
    public void save(
            long id,
            String purpose,
            String details,
            String delivery,
            boolean submit,
            Map<String, String> fields,
            SessionUser user) {
        accounts.lockByAccountId(user.accountId())
                .orElseThrow(() -> new IllegalArgumentException("Tài khoản không tồn tại."));
        var item = accessible(id, user);
        require(
                user.hasRole("STUDENT") && item.getStudentId().equals(user.accountId()),
                "Chỉ chủ hồ sơ được sửa.",
                "Only the owner can edit this application.");
        require(
                EDITABLE.contains(item.getStatus()),
                "Hồ sơ không thể chỉnh sửa ở trạng thái này.",
                "This application cannot be edited now.");
        boolean resubmission = submit && "NEEDS_INFO".equals(item.getStatus());
        purpose = clean(purpose, 2000);
        details = clean(details, 2000);
        require(
                Set.of("ONLINE", "CAMPUS").contains(delivery),
                "Cách nhận kết quả không hợp lệ.",
                "Invalid delivery method.");
        Map<String, String> data = new LinkedHashMap<>();
        for (var field : fields(procedures.findById(item.getProcedureId()).orElseThrow())) {
            String value = fields.getOrDefault("field_" + field.key(), "").trim();
            require(
                    value.length() <= 250,
                    "Thông tin biểu mẫu tối đa 250 ký tự mỗi mục.",
                    "Each form field supports up to 250 characters.");
            if (submit) {
                require(
                        !field.required() || !value.isBlank(),
                        "Vui lòng điền: " + field.label(),
                        "Please complete: " + field.label());
                if (!value.isBlank() && field.type().equals("number"))
                    require(
                            value.matches("[1-9][0-9]{0,8}"),
                            "Số nhập vào phải lớn hơn 0 và tối đa 9 chữ số.",
                            "Enter a positive number of up to 9 digits.");
                if (!value.isBlank() && field.type().equals("date")) {
                    try {
                        java.time.LocalDate.parse(value);
                    } catch (java.time.format.DateTimeParseException e) {
                        throw new IllegalArgumentException(
                                text.t("Ngày không hợp lệ.", "Invalid date."));
                    }
                }
            }
            data.put(field.key(), value);
        }
        try {
            String json = objectMapper.writeValueAsString(data);
            require(json.length() <= 4000, "Thông tin biểu mẫu quá dài.", "Form data is too long.");
            item.setFormData(json);
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            throw new IllegalArgumentException("Không thể lưu biểu mẫu.");
        }
        if (submit) {
            var definition = procedure(item.getProcedureId());
            require(
                    purpose.length() >= 10,
                    "Mục đích cần ít nhất 10 ký tự.",
                    "Enter at least 10 characters for the purpose.");
            require(
                    details.length() >= 10,
                    "Thông tin bổ sung cần ít nhất 10 ký tự.",
                    "Enter at least 10 characters of supporting details.");
            boolean duplicate =
                    applications.findByStudentIdOrderByUpdatedAtDesc(user.accountId()).stream()
                            .anyMatch(
                                    a ->
                                            !a.getApplicationId().equals(id)
                                                    && a.getProcedureId()
                                                            .equals(item.getProcedureId())
                                                    && Set.of(
                                                                    "SUBMITTED",
                                                                    "REVIEWING",
                                                                    "NEEDS_INFO",
                                                                    "APPROVAL_PENDING")
                                                            .contains(a.getStatus()));
            require(
                    !duplicate,
                    "Bạn đã có hồ sơ cùng thủ tục đang được xử lý.",
                    "You already have an active application for this procedure.");
            item.setStatus("SUBMITTED");
            item.setSubmittedAt(LocalDateTime.now());
            item.setDueAt(LocalDateTime.now().plusDays(definition.getProcessingDays()));
            item.setResultNote(null);
        }
        item.setPurpose(purpose);
        item.setDetails(details);
        item.setDelivery(delivery);
        item.setUpdatedAt(LocalDateTime.now());
        applications.save(item);
        event(
                item,
                user,
                submit ? (resubmission ? "RESUBMITTED" : "SUBMITTED") : item.getStatus(),
                text.t(
                        submit ? "Đã nộp hồ sơ để tiếp nhận." : "Đã lưu nội dung.",
                        submit ? "Application submitted." : "Changes saved."),
                false);
        if (submit) {
            var definition = procedure(item.getProcedureId());
            notify(
                    item.getStudentId(),
                    text.t("Hồ sơ đang chờ tiếp nhận ", "Application awaiting intake: ")
                            + item.getReference(),
                    definition.getTitle(),
                    item.getApplicationId());
            if (item.getAssigneeId() != null)
                notifyAccount(
                        item.getAssigneeId(),
                        text.t("Sinh viên đã bổ sung hồ sơ ", "Student resubmitted application ")
                                + item.getReference(),
                        definition.getTitle(),
                        "/staff/applications/" + item.getApplicationId());
            else notifyApplicationTeam(item, definition);
        }
    }

    @Transactional
    public void upload(long id, MultipartFile file, SessionUser user) throws IOException {
        accounts.lockByAccountId(user.accountId())
                .orElseThrow(() -> new IllegalArgumentException("Tài khoản không tồn tại."));
        var item = accessible(id, user);
        require(
                user.hasRole("STUDENT") && EDITABLE.contains(item.getStatus()),
                "Hồ sơ không nhận tài liệu ở trạng thái này.",
                "Documents cannot be changed at this stage.");
        require(
                file != null && !file.isEmpty() && file.getSize() <= 5 * 1024 * 1024,
                "Chọn tệp PDF, PNG hoặc JPG tối đa 5 MB.",
                "Choose a PDF, PNG or JPG file up to 5 MB.");
        require(
                attachments.countByApplicationIdAndAttachmentType(id, "STUDENT") < 4,
                "Mỗi hồ sơ nhận tối đa 4 tài liệu.",
                "Each application supports up to four documents.");
        byte[] bytes = file.getBytes();
        String type =
                bytes.length >= 5
                                && bytes[0] == '%'
                                && bytes[1] == 'P'
                                && bytes[2] == 'D'
                                && bytes[3] == 'F'
                                && bytes[4] == '-'
                        ? "application/pdf"
                        : bytes.length >= 8
                                        && bytes[0] == (byte) 0x89
                                        && bytes[1] == 'P'
                                        && bytes[2] == 'N'
                                        && bytes[3] == 'G'
                                        && bytes[4] == 13
                                        && bytes[5] == 10
                                        && bytes[6] == 26
                                        && bytes[7] == 10
                                ? "image/png"
                                : bytes.length >= 3
                                                && bytes[0] == (byte) 0xff
                                                && bytes[1] == (byte) 0xd8
                                                && bytes[2] == (byte) 0xff
                                        ? "image/jpeg"
                                        : null;
        require(
                type != null,
                "Nội dung tệp không đúng định dạng PDF/PNG/JPG.",
                "The file contents do not match PDF/PNG/JPG.");
        String filename =
                file.getOriginalFilename() == null
                        ? "document"
                        : file.getOriginalFilename().replaceAll("[\\\\/\\r\\n\\p{Cntrl}]", "_");
        if (filename.length() > 180) filename = filename.substring(filename.length() - 180);
        var attachment = new ApplicationAttachment();
        attachment.setApplicationId(id);
        attachment.setFilename(filename);
        attachment.setContentType(type);
        attachment.setContent(bytes);
        attachment.setUploadedAt(LocalDateTime.now());
        attachment.setAttachmentType("STUDENT");
        attachments.save(attachment);
        event(item, user, "UPLOAD", filename, false);
    }

    @Transactional
    public void uploadResult(long id, MultipartFile file, SessionUser user) throws IOException {
        var item = accessible(id, user);
        require(
                user.hasRole("STAFF")
                        || user.hasRole("DEPARTMENT_MANAGER")
                        || user.hasRole("ADMIN"),
                "Chỉ nhân viên phụ trách hoặc quản lý phòng ban được tải tài liệu kết quả.",
                "Only the assigned processor or department manager can upload result files.");
        boolean processor =
                user.hasRole("STAFF")
                        && "REVIEWING".equals(item.getStatus())
                        && Objects.equals(item.getAssigneeId(), user.accountId());
        boolean managerReview =
                (user.hasRole("DEPARTMENT_MANAGER") || user.hasRole("ADMIN"))
                        && "APPROVAL_PENDING".equals(item.getStatus())
                        && !Objects.equals(item.getAssigneeId(), user.accountId());
        boolean approvedFollowUp =
                (user.hasRole("DEPARTMENT_MANAGER") || user.hasRole("ADMIN"))
                        && "APPROVED".equals(item.getStatus());
        require(
                processor || managerReview || approvedFollowUp,
                "Chỉ tải tệp khi đang xử lý, chờ quản lý duyệt hoặc bổ sung hồ sơ đã duyệt.",
                "Upload while processing, awaiting manager approval, or adding a file to an"
                        + " approved application.");
        require(
                attachments.countByApplicationIdAndAttachmentType(id, "RESULT") < 4,
                "Mỗi hồ sơ nhận tối đa 4 tệp kết quả.",
                "Each application supports up to four result files.");
        require(
                file != null && !file.isEmpty() && file.getSize() <= 5 * 1024 * 1024,
                "Chọn tệp PDF, PNG hoặc JPG tối đa 5 MB.",
                "Choose a PDF, PNG or JPG file up to 5 MB.");
        byte[] bytes = file.getBytes();
        String type =
                bytes.length >= 5
                                && bytes[0] == '%'
                                && bytes[1] == 'P'
                                && bytes[2] == 'D'
                                && bytes[3] == 'F'
                                && bytes[4] == '-'
                        ? "application/pdf"
                        : bytes.length >= 8
                                        && bytes[0] == (byte) 0x89
                                        && bytes[1] == 'P'
                                        && bytes[2] == 'N'
                                        && bytes[3] == 'G'
                                        && bytes[4] == 13
                                        && bytes[5] == 10
                                        && bytes[6] == 26
                                        && bytes[7] == 10
                                ? "image/png"
                                : bytes.length >= 3
                                                && bytes[0] == (byte) 0xff
                                                && bytes[1] == (byte) 0xd8
                                                && bytes[2] == (byte) 0xff
                                        ? "image/jpeg"
                                        : null;
        require(
                type != null,
                "Nội dung tệp không đúng định dạng PDF/PNG/JPG.",
                "The file contents do not match PDF/PNG/JPG.");
        String filename =
                file.getOriginalFilename() == null
                        ? "document"
                        : file.getOriginalFilename().replaceAll("[\\\\/\\r\\n\\p{Cntrl}]", "_");
        if (filename.length() > 180) filename = filename.substring(filename.length() - 180);
        var attachment = new ApplicationAttachment();
        attachment.setApplicationId(id);
        attachment.setFilename(filename);
        attachment.setContentType(type);
        attachment.setContent(bytes);
        attachment.setUploadedAt(LocalDateTime.now());
        attachment.setAttachmentType("RESULT");
        attachments.save(attachment);
        event(
                item,
                user,
                "RESULT_FILE",
                text.t("Đã tải tài liệu kết quả: ", "Uploaded result file: ") + filename,
                true);
        if (approvedFollowUp)
            notify(
                    item.getStudentId(),
                    item.getReference()
                            + " · "
                            + text.t("Có tài liệu kết quả mới", "New result document"),
                    filename,
                    id);
    }

    @Transactional(readOnly = true)
    public ApplicationAttachment attachment(long attachmentId, SessionUser user) {
        var file =
                attachments
                        .findById(attachmentId)
                        .orElseThrow(() -> new IllegalArgumentException("Tài liệu không tồn tại."));
        var item = accessible(file.getApplicationId(), user);
        if (user.hasRole("STUDENT")) {
            require(
                    "STUDENT".equals(file.getAttachmentType())
                            || ("RESULT".equals(file.getAttachmentType())
                                    && "APPROVED".equals(item.getStatus())),
                    "Tài liệu kết quả chỉ tải được sau khi hồ sơ được duyệt.",
                    "Result files are available only after approval.");
        }
        return file;
    }

    @Transactional(readOnly = true)
    public List<ApplicationAttachment> resultAttachments(long id, SessionUser user) {
        var item = accessible(id, user);
        if (user.hasRole("STUDENT") && !"APPROVED".equals(item.getStatus())) return List.of();
        return attachments.findByApplicationIdAndAttachmentTypeOrderByUploadedAtAsc(id, "RESULT");
    }

    @Transactional
    public void removeAttachment(long attachmentId, SessionUser user) {
        var file =
                attachments
                        .findById(attachmentId)
                        .orElseThrow(() -> new IllegalArgumentException("Tài liệu không tồn tại."));
        var item = accessible(file.getApplicationId(), user);
        require(
                "STUDENT".equals(file.getAttachmentType()),
                "Chỉ tài liệu do sinh viên tải lên mới có thể gỡ.",
                "Only student-uploaded documents can be removed.");
        require(
                user.hasRole("STUDENT") && EDITABLE.contains(item.getStatus()),
                "Không thể xóa tài liệu đã nộp.",
                "Submitted documents cannot be removed.");
        attachments.delete(file);
        event(
                item,
                user,
                "UPLOAD",
                text.t("Đã gỡ tài liệu: ", "Document removed: ") + file.getFilename(),
                false);
    }

    @Transactional
    public void cancel(long id, SessionUser user) {
        var item = accessible(id, user);
        require(
                user.hasRole("STUDENT")
                        && Set.of("DRAFT", "SUBMITTED", "NEEDS_INFO").contains(item.getStatus()),
                "Hồ sơ đang xử lý hoặc kết thúc không thể hủy.",
                "Applications under review or completed cannot be cancelled.");
        item.setStatus("CANCELLED");
        item.setUpdatedAt(LocalDateTime.now());
        applications.save(item);
        event(
                item,
                user,
                "CANCELLED",
                text.t("Sinh viên hủy hồ sơ.", "Cancelled by student."),
                false);
        if (item.getAssigneeId() != null)
            notifyAccount(
                    item.getAssigneeId(),
                    item.getReference() + " · " + text.status("CANCELLED"),
                    text.t(
                            "Sinh viên đã hủy hồ sơ này.",
                            "The student cancelled this application."),
                    "/staff/workspace");
    }

    @Transactional
    public void review(long id, String action, String note, SessionUser user) {
        var item = accessible(id, user);
        require(
                user.hasRole("STAFF")
                        || user.hasRole("DEPARTMENT_MANAGER")
                        || user.hasRole("ADMIN"),
                "Bạn không có quyền xử lý hồ sơ.",
                "You cannot review applications.");
        note = clean(note, 2000);
        if ("NOTE".equals(action)) {
            require(!note.isBlank(), "Nhập nội dung ghi chú.", "Enter an internal note.");
            event(item, user, "NOTE", note, true);
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        if ("REVIEWING".equals(action)) {
            require(
                    user.hasRole("STAFF"),
                    "Chỉ nhân viên mới tiếp nhận và xử lý hồ sơ.",
                    "Only staff can accept and process an application.");
            require(
                    "SUBMITTED".equals(item.getStatus()),
                    "Hồ sơ không còn ở hàng chờ tiếp nhận.",
                    "This application is no longer awaiting intake.");
            require(
                    item.getAssigneeId() == null || item.getAssigneeId().equals(user.accountId()),
                    "Hồ sơ đã được giao cho nhân viên khác. Hãy yêu cầu giám sát chuyển giao.",
                    "This application is assigned to another staff member. Ask a supervisor to"
                            + " transfer it.");
            item.setAssigneeId(user.accountId());
            item.setAssignedAt(now);
            item.setStatus("REVIEWING");
            item.setUpdatedAt(now);
            applications.save(item);
            event(
                    item,
                    user,
                    "RECEIVED",
                    text.t(
                            "Đã tiếp nhận và bắt đầu xử lý hồ sơ.",
                            "Application received and processing started."),
                    false);
            notify(
                    item.getStudentId(),
                    item.getReference() + " · " + text.t("Đã tiếp nhận", "Received"),
                    text.t(
                            "Nhân viên phụ trách đã bắt đầu kiểm tra hồ sơ.",
                            "The assigned staff member has started reviewing your application."),
                    item.getApplicationId());
            return;
        }
        if ("APPROVED".equals(action) || "REJECTED".equals(action)) {
            require(
                    user.hasRole("DEPARTMENT_MANAGER") || user.hasRole("ADMIN"),
                    "Chỉ quản lý phòng ban hoặc quản trị viên được duyệt kết quả.",
                    "Only a department manager or administrator can decide the outcome.");
            require(
                    "APPROVAL_PENDING".equals(item.getStatus()),
                    "Nhân viên xử lý phải trình hồ sơ chờ duyệt trước.",
                    "The processor must submit the application for approval first.");
            require(
                    item.getAssigneeId() != null,
                    "Hồ sơ phải có nhân viên xử lý trước khi được duyệt.",
                    "A processor must be assigned before an application can be approved.");
            require(
                    !item.getAssigneeId().equals(user.accountId()),
                    "Người xử lý không thể tự duyệt hồ sơ của mình.",
                    "The processor cannot approve their own application.");
            require(
                    note.length() >= 10,
                    "Ghi rõ lý do và kết quả, tối thiểu 10 ký tự.",
                    "Provide a reason and outcome in at least 10 characters.");
            item.setStatus(action);
            item.setResultNote(note);
            item.setDecisionById(user.accountId());
            item.setDecisionAt(now);
            item.setUpdatedAt(now);
            applications.save(item);
            event(item, user, action, note, false);
            notify(
                    item.getStudentId(),
                    item.getReference() + " · " + text.status(action),
                    note,
                    item.getApplicationId());
            notifyAccount(
                    item.getAssigneeId(),
                    item.getReference() + " · " + text.status(action),
                    text.t(
                            "Quản lý đã ghi nhận quyết định cuối cùng.",
                            "The manager recorded the final decision."),
                    "/staff/applications/" + item.getApplicationId());
            return;
        }
        require(
                "REVIEWING".equals(item.getStatus()),
                "Chỉ hồ sơ đang xử lý mới có thể được chuyển bước.",
                "Only an application under review can move to the next step.");
        require(
                item.getAssigneeId() != null && item.getAssigneeId().equals(user.accountId()),
                "Chỉ nhân viên đang phụ trách được cập nhật bước xử lý.",
                "Only the assigned processor can update this step.");
        require(
                Set.of("NEEDS_INFO", "APPROVAL_PENDING").contains(action),
                "Thao tác không hợp lệ.",
                "Invalid action.");
        require(
                note.length() >= 10,
                "Ghi rõ nội dung yêu cầu hoặc đề xuất, tối thiểu 10 ký tự.",
                "Explain the request or recommendation in at least 10 characters.");
        item.setStatus(action);
        item.setResultNote(note);
        item.setUpdatedAt(now);
        applications.save(item);
        event(item, user, action, note, false);
        notify(
                item.getStudentId(),
                item.getReference() + " · " + text.status(action),
                note,
                item.getApplicationId());
        if ("APPROVAL_PENDING".equals(action)) notifyReviewTeam(item);
    }

    @Transactional
    public void assign(long id, Long targetAccountId, String reason, SessionUser user) {
        var item = accessible(id, user);
        boolean manager = user.hasRole("DEPARTMENT_MANAGER");
        boolean assignedStaff =
                user.hasRole("STAFF") && Objects.equals(item.getAssigneeId(), user.accountId());
        require(
                manager || user.hasRole("ADMIN") || assignedStaff,
                "Quản lý phòng ban hoặc nhân viên đang phụ trách mới được phân công/bàn giao.",
                "Only a department manager, administrator, or assigned processor can transfer an"
                        + " application.");
        require(
                !Set.of("DRAFT", "APPROVED", "REJECTED", "CANCELLED").contains(item.getStatus()),
                "Hồ sơ này không thể phân công.",
                "This application cannot be assigned.");
        require(
                targetAccountId != null,
                "Chọn nhân viên nhận hồ sơ.",
                "Choose a staff member to receive the application.");
        reason = clean(reason, 300);
        require(
                reason.length() >= 8,
                "Ghi lý do chuyển giao, tối thiểu 8 ký tự.",
                "Explain the handoff in at least 8 characters.");
        Account target =
                accounts.findById(targetAccountId)
                        .filter(Account::isActive)
                        .orElseThrow(
                                () ->
                                        new IllegalArgumentException(
                                                text.t(
                                                        "Nhân viên nhận không còn hoạt động.",
                                                        "The selected staff member is inactive.")));
        require(
                "STAFF".equals(target.getRole()),
                "Hồ sơ chỉ được giao cho nhân viên xử lý.",
                "Applications must be assigned to a staff processor.");
        require(
                target.getCampus() != null
                        && item.getCampusId().equals(target.getCampus().getCampusId()),
                "Chỉ được giao cho nhân viên cùng cơ sở.",
                "Applications can only be assigned within the same campus.");
        String department = procedure(item.getProcedureId()).getDepartment();
        require(
                department != null
                        && target.getDepartment() != null
                        && department.equalsIgnoreCase(target.getDepartment()),
                "Người nhận phải thuộc đúng phòng ban xử lý hồ sơ.",
                "The recipient must belong to the application’s department.");
        require(
                !manager
                        || (user.department() != null
                                && department.equalsIgnoreCase(user.department())),
                "Quản lý chỉ được điều phối hồ sơ thuộc phòng ban của mình.",
                "Managers may only assign work within their department.");
        require(
                manager || user.hasRole("ADMIN") || item.getAssigneeId() != null,
                "Nhân viên chỉ có thể bàn giao hồ sơ mình đang phụ trách.",
                "Staff can only transfer an application they currently own.");
        Long previousId = item.getAssigneeId();
        require(
                !targetAccountId.equals(previousId),
                "Hồ sơ đã thuộc về nhân viên này.",
                "This application is already assigned to that staff member.");
        LocalDateTime now = LocalDateTime.now();
        item.setAssigneeId(targetAccountId);
        item.setAssignedAt(now);
        item.setUpdatedAt(now);
        applications.save(item);
        boolean transfer = previousId != null;
        String action = transfer ? "TRANSFERRED" : "ASSIGNED";
        event(
                item,
                user,
                action,
                text.t("Được giao cho ", "Assigned to ") + target.getFullName() + ". " + reason,
                false);
        notifyAccount(
                targetAccountId,
                item.getReference() + " · " + text.status(action),
                text.t(
                        "Bạn được phân công xử lý hồ sơ.",
                        "You have been assigned this application."),
                "/staff/applications/" + id);
        if (transfer)
            notifyAccount(
                    previousId,
                    item.getReference() + " · " + text.t("Đã chuyển giao", "Transferred"),
                    text.t("Hồ sơ đã được chuyển cho ", "The application was transferred to ")
                            + target.getFullName()
                            + ".",
                    "/staff/workspace");
        notify(
                item.getStudentId(),
                item.getReference()
                        + " · "
                        + text.t("Đã phân công người phụ trách", "Processor assigned"),
                text.t("Người phụ trách: ", "Assigned processor: ") + target.getFullName() + ".",
                id);
    }

    private void event(
            StudentApplication item,
            SessionUser actor,
            String action,
            String note,
            boolean internal) {
        var e = new ApplicationEvent();
        e.setApplicationId(item.getApplicationId());
        e.setActorId(actor.accountId());
        e.setActorName(actor.fullName());
        e.setAction(action);
        e.setNote(note);
        e.setInternal(internal);
        e.setCreatedAt(LocalDateTime.now());
        events.save(e);
    }

    private void notify(Long accountId, String title, String body, Long applicationId) {
        notifyAccount(accountId, title, body, "/student/applications/" + applicationId);
    }

    private void notifyApplicationTeam(StudentApplication item, ProcedureDefinition definition) {
        List<Account> recipients =
                accounts
                        .findByCampus_CampusIdAndDepartmentIgnoreCaseAndRoleInAndActiveTrueOrderByFullNameAsc(
                                item.getCampusId(),
                                definition.getDepartment(),
                                List.of("STAFF", "DEPARTMENT_MANAGER"));
        if (recipients.isEmpty())
            recipients =
                    accounts.findByCampus_CampusIdAndRoleInAndActiveTrueOrderByFullNameAsc(
                            item.getCampusId(), List.of("STAFF", "DEPARTMENT_MANAGER"));
        String title =
                text.t("Hồ sơ mới chờ tiếp nhận ", "New application awaiting intake: ")
                        + item.getReference();
        String body =
                text.t("Có hồ sơ ", "A new ")
                        + definition.getTitle()
                        + text.t(
                                " đang chờ phòng ban tiếp nhận.",
                                " application is awaiting department intake.");
        recipients.forEach(
                account -> notifyAccount(account.getAccountId(), title, body, "/staff/workspace"));
    }

    private void notifyReviewTeam(StudentApplication item) {
        String department = procedure(item.getProcedureId()).getDepartment();
        if (department == null || department.isBlank()) return;
        String title =
                item.getReference()
                        + " · "
                        + text.t("Chờ quản lý duyệt", "Awaiting manager review");
        String body =
                text.t(
                        "Nhân viên đã trình hồ sơ để quản lý phòng ban xem xét.",
                        "The processor submitted this application for department manager review.");
        accounts.findByCampus_CampusIdAndDepartmentIgnoreCaseAndRoleInAndActiveTrueOrderByFullNameAsc(
                        item.getCampusId(), department, List.of("DEPARTMENT_MANAGER"))
                .forEach(
                        manager ->
                                notifyAccount(
                                        manager.getAccountId(),
                                        title,
                                        body,
                                        "/staff/applications/" + item.getApplicationId()));
    }

    private void notifyAccount(Long accountId, String title, String body, String actionUrl) {
        var n = new Notification();
        n.setAccount(accounts.getReferenceById(accountId));
        n.setTitle(title);
        n.setBody(body.length() > 600 ? body.substring(0, 600) : body);
        n.setActionUrl(actionUrl);
        n.setCreatedAt(LocalDateTime.now());
        notifications.save(n);
        studentEmails.queueStudentUpdate(accountId, title, body, actionUrl);
    }

    private String clean(String value, int max) {
        String result = value == null ? "" : value.trim();
        require(
                result.length() <= max,
                "Nội dung vượt quá độ dài cho phép.",
                "Text exceeds the maximum allowed length.");
        return result;
    }

    public List<ProcedureField> fields(ProcedureDefinition procedure) {
        if (procedure.getFieldsSpec() == null || procedure.getFieldsSpec().isBlank())
            return List.of();
        return java.util.Arrays.stream(procedure.getFieldsSpec().split(";"))
                .map(line -> line.trim().split("\\|", -1))
                .filter(
                        parts ->
                                parts.length == 4
                                        && parts[0].matches("[a-z][a-zA-Z0-9]{0,29}")
                                        && Set.of("text", "number", "date").contains(parts[2]))
                .map(
                        parts ->
                                new ProcedureField(
                                        parts[0], parts[1], parts[2], parts[3].equals("required")))
                .limit(10)
                .toList();
    }

    public Map<String, String> formData(StudentApplication item) {
        if (item.getFormData() == null || item.getFormData().isBlank()) return Map.of();
        try {
            return objectMapper.readValue(
                    item.getFormData(),
                    new com.fasterxml.jackson.core.type.TypeReference<Map<String, String>>() {});
        } catch (java.io.IOException e) {
            return Map.of();
        }
    }

    public record ProcedureField(String key, String label, String type, boolean required) {}

    private void require(boolean condition, String vi, String en) {
        if (!condition) throw new IllegalArgumentException(text.t(vi, en));
    }
}
