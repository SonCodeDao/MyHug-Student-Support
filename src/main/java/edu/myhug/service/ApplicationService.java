package edu.myhug.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import edu.myhug.domain.*;
import edu.myhug.repository.*;
import edu.myhug.web.PortalText;
import edu.myhug.web.SessionUser;
import java.io.IOException;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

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
  private static final Set<String> EDITABLE = Set.of("DRAFT", "NEEDS_INFO");

  @Transactional
  public StudentApplication draft(String procedureId, SessionUser user) {
    return draftFor(procedureId, user, user);
  }

  private StudentApplication draftFor(String procedureId, SessionUser user, SessionUser actor) {
    require(
        user.hasRole("STUDENT"),
        "Chỉ sinh viên được tạo hồ sơ.",
        "Only students can create applications.");
    accounts
        .lockByAccountId(user.accountId())
        .orElseThrow(() -> new IllegalArgumentException("Tài khoản không tồn tại."));
    ProcedureDefinition procedure = procedure(procedureId);
    require(
        user.campusId() != null, "Tài khoản chưa được gắn cơ sở.", "Your account has no campus.");
    var existing =
        applications.findByStudentIdOrderByUpdatedAtDesc(user.accountId()).stream()
            .filter(a -> a.getProcedureId().equals(procedureId) && a.getStatus().equals("DRAFT"))
            .findFirst();
    if (actor.accountId().equals(user.accountId()) && existing.isPresent()) return existing.get();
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
    item.setDelivery(procedure.isOnlineDeliveryAllowed() ? "ONLINE" : "CAMPUS");
    item.setStatus("DRAFT");
    item.setCreatedAt(LocalDateTime.now());
    item.setUpdatedAt(item.getCreatedAt());
    applications.save(item);
    event(item, actor, "DRAFT", text.t("Đã tạo bản nháp.", "Draft created."), false);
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
                    text.t("Thủ tục không còn tiếp nhận.", "This procedure is not available.")));
  }

  @Transactional(readOnly = true)
  public StudentApplication accessible(long id, SessionUser user) {
    return requireAccess(applications.findById(id), user);
  }

  private StudentApplication lockAccessible(long id, SessionUser user) {
    var item = requireAccess(applications.findForUpdate(id), user);
    require(!adminReadOnly(item, user),
        "Quản trị chỉ được xem hồ sơ đang do nhân viên xử lý.",
        "Administrators can only view applications being handled by staff.");
    return item;
  }

  private StudentApplication requireAccess(
      java.util.Optional<StudentApplication> found, SessionUser user) {
    var item =
        found
            .orElseThrow(
                () ->
                    new IllegalArgumentException(
                        text.t("Không tìm thấy hồ sơ.", "Application not found.")));
    boolean student = user.hasRole("STUDENT") && item.getStudentId().equals(user.accountId());
    boolean sameCampus = item.getCampusId().equals(user.campusId());
    boolean staff =
        sameCampus
            && (user.hasRole("SUPERVISOR")
                || (user.hasRole("STAFF") && visibleInStaffInbox(item, user)));
    boolean departmentManager =
        user.hasRole("DEPARTMENT_MANAGER")
            && sameCampus
            && managerCanView(item, user);
    require(
        student || staff || departmentManager || user.hasRole("ADMIN"),
        "Bạn không có quyền xem hồ sơ này.",
        "You cannot access this application.");
    return item;
  }

  public boolean visibleInStaffInbox(StudentApplication item, SessionUser user) {
    if (!inRoutingDepartment(item, user)) return false;
    return java.util.Objects.equals(item.getAssigneeId(), user.accountId())
        || Objects.equals(item.getPendingAssigneeId(), user.accountId())
        || (item.getAssigneeId() == null && "SUBMITTED".equals(item.getStatus()));
  }

  public String routingDepartment(StudentApplication item) {
    if (item.getRoutingDepartment() != null) return item.getRoutingDepartment();
    return procedures.findById(item.getProcedureId()).map(ProcedureDefinition::getDepartment)
        .orElse(null);
  }

  private boolean inRoutingDepartment(StudentApplication item, SessionUser user) {
    return user.department() != null && user.department().equalsIgnoreCase(routingDepartment(item));
  }

  public boolean managerCanView(StudentApplication item, SessionUser user) {
    return inRoutingDepartment(item, user) || Objects.equals(item.getReviewerOverrideId(), user.accountId())
        || (user.department() != null && user.department().equalsIgnoreCase(item.getPendingDepartment()));
  }

  public static boolean adminReadOnly(StudentApplication item, SessionUser user) {
    return user.hasRole("ADMIN") && item.getAssigneeId() != null
        && Set.of("SUBMITTED", "REVIEWING", "NEEDS_INFO").contains(item.getStatus());
  }

  public boolean canDecide(StudentApplication item, SessionUser user) {
    if (adminReadOnly(item, user)) return false;
    if (!user.hasRole("ADMIN") && !user.hasRole("DEPARTMENT_MANAGER")) return false;
    if (events.existsByApplicationIdAndActionAndActorId(item.getApplicationId(), "RECUSED", user.accountId())
        || Objects.equals(item.getRecusedReviewerId(), user.accountId())
        || Objects.equals(item.getAssigneeId(), user.accountId())) return false;
    if (item.getReviewerOverrideId() != null) {
      return Objects.equals(item.getReviewerOverrideId(), user.accountId())
          && (user.hasRole("ADMIN") || user.hasRole("DEPARTMENT_MANAGER"));
    }
    return user.hasRole("ADMIN") || (user.hasRole("DEPARTMENT_MANAGER") && inRoutingDepartment(item, user));
  }

  private boolean sameDepartment(String procedureId, SessionUser user) {
    return user.department() != null && procedures.findById(procedureId)
        .map(definition -> user.department().equalsIgnoreCase(definition.getDepartment()))
        .orElse(false);
  }

  private void resumeAfterSupplement(StudentApplication item, LocalDateTime now) {
    item.setStatus(item.getAssigneeId() == null ? "SUBMITTED" : "REVIEWING");
    if (item.getDueAt() != null && item.getInformationRequestedAt() != null) {
      item.setDueAt(item.getDueAt().plus(
          java.time.Duration.between(item.getInformationRequestedAt(), now)));
    }
    item.setInformationRequestedAt(null);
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
    saveFor(id, purpose, details, delivery, submit, fields, user, user);
  }

  @Transactional(rollbackFor = IOException.class)
  public void saveWithAttachment(long id, String purpose, String details, String delivery,
      boolean submit, Map<String, String> fields, MultipartFile file, SessionUser user)
      throws IOException {
    if (file != null && !file.isEmpty()) upload(id, file, user);
    saveFor(id, purpose, details, delivery, submit, fields, user, user);
  }

  private void saveFor(
      long id, String purpose, String details, String delivery, boolean submit,
      Map<String, String> fields, SessionUser user, SessionUser actor) {
    accounts
        .lockByAccountId(user.accountId())
        .orElseThrow(() -> new IllegalArgumentException("Tài khoản không tồn tại."));
    var item = lockAccessible(id, user);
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
    details = details == null || details.isBlank() ? item.getDetails() : clean(details, 2000);
    require(
        "CAMPUS".equals(delivery) || ("ONLINE".equals(delivery)
            && ProcedureDefinition.allowsOnlineDelivery(item.getProcedureId())),
        "Cách nhận này không áp dụng cho thủ tục đã chọn.",
        "Invalid delivery method.");
    Map<String, String> data = new LinkedHashMap<>();
    for (var field : fields(procedures.findById(item.getProcedureId()).orElseThrow())) {
      String value = fields.getOrDefault("field_" + field.key(), "").trim();
      if (value.length() > 250) {
        throw new InvalidApplicationField("field_" + field.key(), field.label() + " tối đa 250 ký tự.");
      }
      if (submit) {
        if (field.required() && value.isBlank()) {
          throw new InvalidApplicationField("field_" + field.key(),
              text.t("Vui lòng điền: ", "Please complete: ") + field.label());
        }
        if (!value.isBlank() && field.type().equals("number") && !value.matches("[1-9][0-9]{0,8}")) {
          throw new InvalidApplicationField("field_" + field.key(),
              field.label() + text.t(" phải là số nguyên dương, tối đa 9 chữ số.",
                  " must be a positive whole number with up to 9 digits."));
        }
        if (!value.isBlank() && field.type().equals("date")) {
          try {
            var date = java.time.LocalDate.parse(value);
            if ((Set.of("lostDate", "foundDate", "activityDate", "incidentDate").contains(field.key())
                    && date.isAfter(java.time.LocalDate.now()))
                || date.getYear() < 1900 || date.getYear() > 9999) {
              throw new InvalidApplicationField("field_" + field.key(),
                  field.label() + text.t(" không hợp lệ.", " is invalid."));
            }
          } catch (java.time.format.DateTimeParseException e) {
            throw new InvalidApplicationField("field_" + field.key(),
                field.label() + text.t(" không hợp lệ.", " is invalid."));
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
      if (requiresPurpose(definition) && purpose.length() < 10) {
        throw new InvalidApplicationField("purpose",
            text.t("Mục đích cần ít nhất 10 ký tự.", "Enter at least 10 characters for the purpose."));
      }
      if (definition.isIdPhotoRequired() && !hasIdPhoto(id)) {
        throw new InvalidApplicationField("file", "Bạn cần đính kèm ảnh chân dung PNG hoặc JPG.");
      }
      var activeApplications =
          applications.findByStudentIdOrderByUpdatedAtDesc(user.accountId()).stream()
              .filter(a -> Set.of("SUBMITTED", "REVIEWING", "NEEDS_INFO", "APPROVAL_PENDING")
                  .contains(a.getStatus()))
              .toList();
      boolean duplicate =
          activeApplications.stream()
              .anyMatch(
                  a ->
                      !a.getApplicationId().equals(id)
                          && a.getProcedureId().equals(item.getProcedureId()));
      require(
          !duplicate,
          "Bạn đã có hồ sơ cùng thủ tục đang được xử lý.",
          "You already have an active application for this procedure.");
      if (!resubmission && actor.accountId().equals(user.accountId())) {
        require(
            activeApplications.stream().filter(a -> !Boolean.TRUE.equals(a.getCounterIntake()))
                .count() < 3,
            "Bạn đã có 3 hồ sơ trực tuyến đang mở. Hãy chờ một hồ sơ kết thúc để nộp hồ sơ mới.",
            "You have 3 open online applications. Wait for one to finish before submitting another.");
      }
      if (resubmission) {
        resumeAfterSupplement(item, LocalDateTime.now());
      } else {
        item.setStatus("SUBMITTED");
        item.setSubmittedAt(LocalDateTime.now());
        item.setDueAt(item.getSubmittedAt().plusDays(definition.getProcessingDays()));
      }
      item.setResultNote(null);
    }
    if (!actor.accountId().equals(user.accountId())) item.setCounterIntake(true);
    item.setPurpose(purpose);
    item.setDetails(details);
    item.setDelivery(delivery);
    item.setUpdatedAt(LocalDateTime.now());
    applications.save(item);
    event(
        item,
        actor,
        submit ? (resubmission ? "RESUBMITTED" : "SUBMITTED") : item.getStatus(),
        text.t(
            submit ? (resubmission ? "Đã nộp bổ sung." : "Đã nộp hồ sơ để tiếp nhận.")
                : "Đã lưu nội dung.",
            submit ? (resubmission ? "Supplement submitted." : "Application submitted.")
                : "Changes saved."),
        false);
    if (submit) {
      var definition = procedure(item.getProcedureId());
      notify(
          item.getStudentId(),
          (resubmission
              ? text.t("Đã nhận bổ sung ", "Supplement received: ")
              : text.t("Hồ sơ đang chờ tiếp nhận ", "Application awaiting intake: "))
              + item.getDisplayReference(),
          definition.getTitle(),
          item.getApplicationId());
      if (item.getAssigneeId() != null)
        notifyAccount(
            item.getAssigneeId(),
            text.t("Sinh viên đã bổ sung hồ sơ ", "Student resubmitted application ")
                + item.getDisplayReference(),
            definition.getTitle(),
            "/staff/applications/" + item.getApplicationId());
      else notifyApplicationTeam(item, definition);
    }
  }

  @Transactional(rollbackFor = IOException.class)
  public StudentApplication receiveAtCounter(
      String studentCode, String procedureId, String purpose, String details,
      String delivery, Map<String, String> fields, MultipartFile file, SessionUser staff) throws IOException {
    require(staff.hasRole("STAFF") && sameDepartment(procedureId, staff),
        "Thủ tục này không thuộc quầy của bạn.", "This procedure is outside your department.");
    Account student = accounts.findByStudentIdIgnoreCase(studentCode.strip()).orElseThrow(
        () -> new IllegalArgumentException("Không tìm thấy sinh viên tại cơ sở này."));
    require(student.isActive() && "STUDENT".equals(student.getRole())
            && student.getCampus() != null && student.getCampus().getCampusId().equals(staff.campusId()),
        "Không tìm thấy sinh viên tại cơ sở này.", "Student not found at this campus.");
    SessionUser owner = new SessionUser(student.getAccountId(), student.getUsername(),
        student.getFullName(), "STUDENT", staff.campusId());
    var item = draftFor(procedureId, owner, staff);
    if (file != null && !file.isEmpty()) storeStudentAttachment(item.getApplicationId(), file, staff, item);
    saveFor(item.getApplicationId(), purpose, details, delivery, true, fields, owner, staff);
    review(item.getApplicationId(), "REVIEWING", "", staff);
    return item;
  }

  @Transactional
  public void supplementAtCounter(
      long id, String studentCode, MultipartFile file, SessionUser staff) throws IOException {
    var item = counterApplication(id, studentCode, staff);
    require(canSupplementAtCounter(item),
        "Hồ sơ không còn nhận bổ sung.", "This application no longer accepts supplements.");
    storeStudentAttachment(id, file, staff, item);
    LocalDateTime now = LocalDateTime.now();
    if ("NEEDS_INFO".equals(item.getStatus())) resumeAfterSupplement(item, now);
    if ("APPROVAL_PENDING".equals(item.getStatus())) {
      item.setStatus("REVIEWING");
      item.setDecisionRequested(null);
      item.setResultNote(null);
    }
    item.setUpdatedAt(now);
    applications.save(item);
    event(item, staff, "COUNTER_SUPPLEMENT", text.t(
        "Đã tiếp nhận tài liệu tại quầy.", "Supplement received at the counter."), false);
    if (item.getAssigneeId() != null) {
      notifyAccount(item.getAssigneeId(), item.getDisplayReference() + " · " + text.t(
          "Vừa bổ sung tại quầy", "New counter supplement"),
          text.t("Kiểm tra tài liệu mới trong hồ sơ.", "Review the new file in the application."),
          "/staff/applications/" + id);
    }
  }

  @Transactional
  public void deliverAtCounter(long id, String studentCode, SessionUser staff) {
    var item = counterApplication(id, studentCode, staff);
    if (item.getDeliveredAt() != null) return;
    require(canDeliverAtCounter(item),
        "Hồ sơ chưa sẵn sàng để trả tại quầy.", "This application is not ready for collection.");
    item.setDeliveredAt(LocalDateTime.now());
    item.setUpdatedAt(item.getDeliveredAt());
    applications.save(item);
    event(item, staff, "DELIVERED", text.t("Đã trả kết quả tại quầy.", "Collected at the counter."), false);
    notify(item.getStudentId(), item.getDisplayReference(), text.t(
        "Đã trả kết quả tại quầy.", "Your result was collected at the counter."), id);
  }

  @Transactional(readOnly = true)
  public StudentApplication findAtCounter(long id, String studentCode, SessionUser staff) {
    return verifyCounterApplication(applications.findById(id).orElse(null), studentCode, staff);
  }

  public static boolean canSupplementAtCounter(StudentApplication item) {
    return Set.of("SUBMITTED", "REVIEWING", "NEEDS_INFO", "APPROVAL_PENDING").contains(item.getStatus());
  }

  public static boolean canDeliverAtCounter(StudentApplication item) {
    return "APPROVED".equals(item.getStatus()) && "CAMPUS".equals(item.getDelivery())
        && item.getDeliveredAt() == null && item.getCorrectionReason() == null;
  }

  private StudentApplication counterApplication(long id, String studentCode, SessionUser staff) {
    return verifyCounterApplication(applications.findForUpdate(id).orElse(null), studentCode, staff);
  }

  private StudentApplication verifyCounterApplication(
      StudentApplication item, String studentCode, SessionUser staff) {
    require(item != null && staff.hasRole("STAFF") && item.getCampusId().equals(staff.campusId())
            && inRoutingDepartment(item, staff)
            && accounts.findByStudentIdIgnoreCase(studentCode.strip())
                .map(account -> Objects.equals(account.getAccountId(), item.getStudentId()))
                .orElse(false),
        "Không tìm thấy hồ sơ tại quầy này.", "Application not found at this counter.");
    return item;
  }

  @Transactional
  public void upload(long id, MultipartFile file, SessionUser user) throws IOException {
    accounts
        .lockByAccountId(user.accountId())
        .orElseThrow(() -> new IllegalArgumentException("Tài khoản không tồn tại."));
    var item = accessible(id, user);
    require(
        user.hasRole("STUDENT") && EDITABLE.contains(item.getStatus()),
        "Hồ sơ không nhận tài liệu ở trạng thái này.",
        "Documents cannot be changed at this stage.");
    storeStudentAttachment(id, file, user, item);
  }

  private void storeStudentAttachment(
      long id, MultipartFile file, SessionUser actor, StudentApplication item) throws IOException {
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
    if (procedures.findById(item.getProcedureId()).orElseThrow().isIdPhotoRequired()) {
      if (!type.startsWith("image/")) {
        throw new InvalidApplicationField("file", "Hồ sơ cấp thẻ chỉ nhận ảnh PNG hoặc JPG.");
      }
      try {
        TemporaryStudentCardService.readPortrait(bytes);
      } catch (IOException invalidImage) {
        throw new InvalidApplicationField("file", "Ảnh không đọc được hoặc quá lớn. Hãy chọn lại ảnh PNG hoặc JPG.");
      }
    }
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
    event(item, actor, "UPLOAD", filename, false);
  }

  @Transactional
  public void uploadResult(long id, MultipartFile file, SessionUser user) throws IOException {
    var item = lockAccessible(id, user);
    require(
        user.hasRole("STAFF") || user.hasRole("DEPARTMENT_MANAGER") || user.hasRole("ADMIN"),
        "Chỉ nhân viên phụ trách hoặc quản lý phòng ban được tải tài liệu kết quả.",
        "Only the assigned processor or department manager can upload result files.");
    boolean processor =
        user.hasRole("STAFF")
            && "REVIEWING".equals(item.getStatus())
            && Objects.equals(item.getAssigneeId(), user.accountId());
    boolean managerReview =
        (user.hasRole("DEPARTMENT_MANAGER") || user.hasRole("ADMIN"))
            && "APPROVAL_PENDING".equals(item.getStatus())
            && canDecide(item, user);
    boolean approvedFollowUp =
        canDecide(item, user) && "APPROVED".equals(item.getStatus())
            && item.getCorrectionReason() == null;
    require(
        processor || managerReview || approvedFollowUp,
        "Chỉ tải tệp khi đang xử lý, chờ quản lý duyệt hoặc bổ sung hồ sơ đã duyệt.",
        "Upload while processing, awaiting manager approval, or adding a file to an"
            + " approved application.");
    require(
        attachments.countByApplicationIdAndAttachmentType(id, "RESULT") < 4,
        "Mỗi hồ sơ nhận tối đa 4 tệp kết quả.",
        "Each application supports up to four result files.");
    var attachment = buildResultAttachment(id, file);
    attachments.save(attachment);
    item.setUpdatedAt(LocalDateTime.now());
    applications.save(item);
    event(
        item,
        user,
        "RESULT_FILE",
        text.t("Đã tải tài liệu kết quả: ", "Uploaded result file: ") + attachment.getFilename(),
        true);
    if (approvedFollowUp)
      notify(
          item.getStudentId(),
          item.getDisplayReference() + " · " + text.t("Có tài liệu kết quả mới", "New result document"),
          attachment.getFilename(),
          id);
  }

  private ApplicationAttachment buildResultAttachment(long id, MultipartFile file) throws IOException {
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
    return attachment;
  }

  @Transactional(readOnly = true)
  public ApplicationAttachment attachment(long attachmentId, SessionUser user) {
    var file =
        attachments
            .findById(attachmentId)
            .orElseThrow(() -> new IllegalArgumentException("Tài liệu không tồn tại."));
    var item = accessible(file.getApplicationId(), user);
    if ("SUPERSEDED".equals(file.getAttachmentType())) {
      require(canDecide(item, user), "Tài liệu đã được thay thế.", "This document has been superseded.");
    }
    if (user.hasRole("STUDENT")) {
      require(
          "STUDENT".equals(file.getAttachmentType())
              || ("RESULT".equals(file.getAttachmentType()) && "APPROVED".equals(item.getStatus())
                  && "ONLINE".equals(item.getDelivery())
                  && ProcedureDefinition.allowsOnlineDelivery(item.getProcedureId())),
          "Chỉ tải được kết quả đã phát hành theo hình thức trực tuyến.",
          "Only results issued for online delivery can be downloaded.");
    }
    return file;
  }

  @Transactional
  public void requestCorrection(long id, String reason, SessionUser student) {
    var item = lockAccessible(id, student);
    reason = clean(reason, 1000);
    require(student.hasRole("STUDENT") && "APPROVED".equals(item.getStatus())
            && item.getCorrectionReason() == null && reason.length() >= 10,
        "Chỉ được gửi một yêu cầu đính chính đang mở cho hồ sơ đã có kết quả.",
        "An approved application can have only one open correction request.");
    item.setCorrectionReason(reason);
    item.setUpdatedAt(LocalDateTime.now());
    applications.save(item);
    event(item, student, "CORRECTION_REQUESTED", reason, false);
    notifyReviewTeam(item);
  }

  @Transactional
  public void decideCorrection(
      long id, Long version, boolean publish, String note, Long replacesId,
      MultipartFile file, SessionUser reviewer) throws IOException {
    var item = lockAccessible(id, reviewer);
    note = clean(note, 1000);
    require(canDecide(item, reviewer) && "APPROVED".equals(item.getStatus())
            && item.getCorrectionReason() != null && Objects.equals(item.getVersion(), version)
            && note.length() >= 10,
        "Hồ sơ đã thay đổi, bạn chưa có quyền hoặc nội dung chưa đủ.",
        "The application changed, you lack permission, or the note is incomplete.");
    if (publish) {
      var issued = attachments.findByApplicationIdAndAttachmentTypeOrderByUploadedAtAsc(id, "RESULT");
      require(issued.isEmpty() || replacesId != null,
          "Chọn tài liệu đã cấp cần thay thế.", "Choose the issued document to replace.");
      if (replacesId != null) {
        var replaced = issued.stream()
            .filter(attachment -> Objects.equals(attachment.getAttachmentId(), replacesId))
            .findFirst().orElseThrow(() -> new IllegalArgumentException("Tài liệu cần thay không còn hiệu lực."));
        var replacement = buildResultAttachment(id, file);
        replaced.setAttachmentType("SUPERSEDED");
        attachments.save(replaced);
        attachments.save(replacement);
      } else if (file != null && !file.isEmpty()) {
        attachments.save(buildResultAttachment(id, file));
      }
      event(item, reviewer, "RESULT_PREVIOUS", Objects.toString(item.getResultNote(), ""), true);
      item.setResultNote(note);
      item.setCorrectionVersion(item.getCorrectionVersion() == null ? 1 : item.getCorrectionVersion() + 1);
      item.setDeliveredAt(null);
    }
    item.setCorrectionReason(null);
    item.setUpdatedAt(LocalDateTime.now());
    applications.save(item);
    String action = publish ? "CORRECTION_PUBLISHED" : "CORRECTION_DECLINED";
    event(item, reviewer, action, note, false);
    notify(item.getStudentId(),
        item.getDisplayReference() + (publish ? " · Đã đính chính kết quả" : " · Phản hồi đính chính"),
        note, id);
  }

  @Transactional(readOnly = true)
  public List<ApplicationAttachment> archivedResults(long id, SessionUser user) {
    var item = accessible(id, user);
    if (user.hasRole("STUDENT") || !canDecide(item, user)) return List.of();
    return attachments.findByApplicationIdAndAttachmentTypeOrderByUploadedAtAsc(id, "SUPERSEDED");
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
    var item = lockAccessible(id, user);
    require(
        user.hasRole("STUDENT")
            && Set.of("DRAFT", "SUBMITTED", "NEEDS_INFO").contains(item.getStatus()),
        "Hồ sơ đang xử lý hoặc kết thúc không thể hủy.",
        "Applications under review or completed cannot be cancelled.");
    item.setStatus("CANCELLED");
    item.setPendingDepartment(null);
    item.setPendingAssigneeId(null);
    item.setHandoffDueAt(null);
    item.setUpdatedAt(LocalDateTime.now());
    applications.save(item);
    event(item, user, "CANCELLED", text.t("Sinh viên hủy hồ sơ.", "Cancelled by student."), false);
    if (item.getAssigneeId() != null)
      notifyAccount(
          item.getAssigneeId(),
          item.getDisplayReference() + " · " + text.status("CANCELLED"),
          text.t("Sinh viên đã hủy hồ sơ này.", "The student cancelled this application."),
          "/staff/workspace");
  }

  @Transactional
  public void review(long id, String action, String note, SessionUser user) {
    review(id, action, note, null, user);
  }

  @Transactional
  public void review(long id, String action, String note, Long expectedVersion, SessionUser user) {
    review(id, action, note, expectedVersion, user, null);
  }

  @Transactional
  public boolean sendToRecipient(long id, Long recipientId, String reason, SessionUser user) {
    var recipient = accounts.findById(recipientId)
        .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy người nhận."));
    if ("STAFF".equals(recipient.getRole())) {
      assign(id, recipientId, reason, user);
      return false;
    }
    review(id, "REFER", reason, null, user, recipientId);
    return true;
  }

  private void review(long id, String action, String note, Long expectedVersion, SessionUser user,
      Long reviewerId) {
    var item = lockAccessible(id, user);
    require(expectedVersion == null || Objects.equals(expectedVersion, item.getVersion()),
        "Hồ sơ vừa thay đổi. Mở lại để kiểm tra trước khi quyết định.",
        "The application changed. Review the current version before deciding.");
    require(
        user.hasRole("STAFF") || user.hasRole("DEPARTMENT_MANAGER") || user.hasRole("ADMIN"),
        "Bạn không có quyền xử lý hồ sơ.",
        "You cannot review applications.");
    note = clean(note, 2000);
    if ("NOTE".equals(action)) {
      require(
          canDecide(item, user) || Objects.equals(item.getAssigneeId(), user.accountId()),
          "Chỉ người phụ trách mới được ghi chú hồ sơ.",
          "Only the assigned processor can add notes.");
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
          item.getDisplayReference() + " · " + text.t("Đã tiếp nhận", "Received"),
          text.t(
              "Nhân viên phụ trách đã bắt đầu kiểm tra hồ sơ.",
              "The assigned staff member has started reviewing your application."),
          item.getApplicationId());
      return;
    }
    if (Set.of("RETURN", "APPROVED", "REJECTED").contains(action)) {
      require(canDecide(item, user),
          "Hồ sơ phải do người có thẩm quyền và không có xung đột duyệt.",
          "A qualified reviewer without a conflict must decide this application.");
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
      if ("RETURN".equals(action)) {
        item.setStatus("REVIEWING");
        item.setDecisionRequested(null);
        item.setUpdatedAt(now);
        applications.save(item);
        event(item, user, "RETURNED", note, true);
        notifyAccount(item.getAssigneeId(), item.getDisplayReference() + " · " + text.t(
            "Trưởng phòng đã phản hồi", "Department manager replied"), note,
            "/staff/applications/" + id);
        return;
      }
      require(!Boolean.TRUE.equals(item.getDecisionRequested()),
          "Hãy trả ý kiến cho nhân viên trước khi duyệt kết quả cuối.",
          "Return the decision to the processor before final approval.");
      item.setStatus(action);
      item.setResultNote(note);
      item.setDecisionById(user.accountId());
      item.setDecisionAt(now);
      item.setUpdatedAt(now);
      applications.save(item);
      event(item, user, action, note, false);
      notify(
          item.getStudentId(),
          item.getDisplayReference() + " · " + text.status(action),
          note,
          item.getApplicationId());
      notifyAccount(
          item.getAssigneeId(),
          item.getDisplayReference() + " · " + text.status(action),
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
        Set.of("NEEDS_INFO", "APPROVAL_PENDING", "REFER", "DELIVER_RESULT").contains(action),
        "Thao tác không hợp lệ.",
        "Invalid action.");
    require(
        "NEEDS_INFO".equals(action) || (item.getPendingAssigneeId() == null && item.getPendingDepartment() == null),
        "Hoàn tất hoặc thu hồi bàn giao trước khi trả kết quả hoặc xin ý kiến.",
        "Complete or cancel the handoff before issuing the result or requesting advice.");
    require(
        note.length() >= 10,
        "Ghi rõ nội dung yêu cầu hoặc đề xuất, tối thiểu 10 ký tự.",
        "Explain the request or recommendation in at least 10 characters.");
    boolean seniorReview = ProcedureDefinition.requiresSeniorReview(item.getProcedureId());
    boolean directResult = "DELIVER_RESULT".equals(action);
    require(!directResult || !seniorReview,
        "Thủ tục này cần cấp trên xác nhận trước khi trả kết quả.",
        "This procedure requires senior review before issuing a result.");
    boolean referral = "REFER".equals(action);
    if (referral && reviewerId != null) {
      require(referralRecipients(item, user).stream()
              .anyMatch(candidate -> Objects.equals(candidate.getAccountId(), reviewerId)),
          "Người được chọn không thể nhận hồ sơ để cho ý kiến.",
          "The selected recipient cannot review this application.");
      item.setReviewerOverrideId(reviewerId);
    }
    boolean advisory = referral && !seniorReview;
    String nextStatus = directResult ? "APPROVED" : referral ? "APPROVAL_PENDING" : action;
    if (directResult) {
      item.setDecisionAt(now);
    }
    item.setStatus(nextStatus);
    item.setDecisionRequested(advisory ? true : null);
    item.setInformationRequestedAt("NEEDS_INFO".equals(action) ? now : null);
    item.setResultNote(advisory ? null : note);
    item.setUpdatedAt(now);
    applications.save(item);
    event(item, user, action, note, advisory);
    notify(
        item.getStudentId(),
        item.getDisplayReference() + " · "
            + (directResult ? text.t("Đã có kết quả", "Result available") : text.status(nextStatus)),
        advisory ? text.t("Đang chờ cấp trên cho ý kiến.", "Awaiting a manager response.") : note,
        item.getApplicationId());
    if ("APPROVAL_PENDING".equals(nextStatus)) notifyReviewTeam(item);
  }

  public record ResultAttribution(String processor, String finalIssuer) {
    public static final String OFFICE = "Phòng Công tác Sinh viên";
  }

  public ResultAttribution resultAttribution(StudentApplication item) {
    String processor = resultAccountName(item.getAssigneeId());
    String issuer = resultAccountName(item.getDecisionById());
    for (var event : events.findByApplicationIdOrderByCreatedAtAscEventIdAsc(
        item.getApplicationId())) {
      if (Set.of("APPROVED", "DELIVER_RESULT", "CORRECTION_PUBLISHED").contains(event.getAction())
          && event.getActorName() != null && !event.getActorName().isBlank()) {
        issuer = event.getActorName();
      }
    }
    return new ResultAttribution(processor, issuer);
  }

  private String resultAccountName(Long accountId) {
    return accountId == null ? null : accounts.findById(accountId).map(Account::getFullName).orElse(null);
  }

  public List<String> availableDestinationDepartments(StudentApplication item) {
    String source = routingDepartment(item);
    return accounts.findByCampus_CampusIdAndRoleInAndActiveTrueOrderByFullNameAsc(
        item.getCampusId(), List.of("DEPARTMENT_MANAGER")).stream()
        .map(Account::getDepartment).filter(Objects::nonNull)
        .filter(department -> !department.isBlank() && !department.equalsIgnoreCase(source))
        .distinct().sorted().toList();
  }

  @Transactional
  public void routeDepartment(
      long id, String action, String target, String rawReason, Long version, SessionUser user) {
    var item = lockAccessible(id, user);
    require(Objects.equals(version, item.getVersion()) && canAssign(item),
        "Hồ sơ vừa thay đổi hoặc không thể chuyển phòng.", "The application changed or cannot be routed.");
    String pending = item.getPendingDepartment();
    boolean sourceManager = user.hasRole("ADMIN")
        || (user.hasRole("DEPARTMENT_MANAGER") && inRoutingDepartment(item, user));
    boolean destinationManager = user.hasRole("DEPARTMENT_MANAGER")
        && pending != null && pending.equalsIgnoreCase(user.department());
    String reason = clean(rawReason, 300);
    if ("REQUEST".equals(action)) {
      require(sourceManager && pending == null && item.getPendingAssigneeId() == null
              && availableDestinationDepartments(item).contains(target) && reason.length() >= 10,
          "Chọn phòng nhận hợp lệ và ghi lý do chuyển.", "Choose an eligible department and give a reason.");
      item.setPendingDepartment(target);
      event(item, user, "DEPT_REQUESTED", target + " · " + reason, true);
      accounts.findByCampus_CampusIdAndDepartmentIgnoreCaseAndRoleInAndActiveTrueOrderByFullNameAsc(
              item.getCampusId(), target, List.of("DEPARTMENT_MANAGER"))
          .forEach(manager -> notifyAccount(manager.getAccountId(),
              item.getDisplayReference() + " · Mời nhận hồ sơ", reason, "/staff/applications/" + id));
    } else if ("ACCEPT".equals(action)) {
      require(destinationManager, "Chỉ trưởng phòng nhận được xác nhận.", "Only the receiving manager can confirm.");
      item.setRoutingDepartment(pending);
      item.setPendingDepartment(null);
      item.setAssigneeId(null);
      item.setAssignedAt(null);
      item.setReviewerOverrideId(null);
      if (!"NEEDS_INFO".equals(item.getStatus())) item.setStatus("SUBMITTED");
      event(item, user, "DEPT_ACCEPTED", pending, false);
      notifyApplicationTeam(item, procedure(item.getProcedureId()));
      notify(item.getStudentId(), item.getDisplayReference() + " · Phòng phụ trách mới", pending, id);
    } else {
      require(pending != null && reason.length() >= 10
              && (("DECLINE".equals(action) && destinationManager)
                  || ("WITHDRAW".equals(action) && sourceManager)),
          "Chỉ bên có trách nhiệm mới được hủy hoặc từ chối và phải nêu lý do.",
          "Only the responsible party may withdraw or decline with a reason.");
      item.setPendingDepartment(null);
      event(item, user, "DEPT_RETURNED", pending + " · " + reason, true);
      if (item.getAssigneeId() != null) {
        notifyAccount(item.getAssigneeId(), item.getDisplayReference() + " · Chuyển phòng đã hủy",
            reason, "/staff/applications/" + id);
      }
    }
    item.setUpdatedAt(LocalDateTime.now());
    applications.save(item);
  }

  public boolean needsReviewerRecovery(StudentApplication item, Account assignedReviewer) {
    return item.getReviewerOverrideId() != null
        && ("APPROVAL_PENDING".equals(item.getStatus()) || item.getCorrectionReason() != null)
        && !eligibleReviewer(item, assignedReviewer);
  }

  private boolean eligibleReviewer(StudentApplication item, Account candidate) {
    return candidate != null && candidate.isActive()
        && !Objects.equals(candidate.getAccountId(), item.getAssigneeId())
        && ("ADMIN".equals(candidate.getRole())
            || ("DEPARTMENT_MANAGER".equals(candidate.getRole()) && candidate.getCampus() != null
                && item.getCampusId().equals(candidate.getCampus().getCampusId())));
  }

  public List<Account> referralRecipients(StudentApplication item, SessionUser user) {
    if (!"REVIEWING".equals(item.getStatus()) || !Objects.equals(item.getAssigneeId(), user.accountId())
        || item.getPendingAssigneeId() != null || item.getPendingDepartment() != null) {
      return List.of();
    }
    var eligible = replacementReviewers(item, user);
    String department = routingDepartment(item);
    var managers = eligible.stream()
        .filter(candidate -> "DEPARTMENT_MANAGER".equals(candidate.getRole()) && department != null
            && department.equalsIgnoreCase(candidate.getDepartment()))
        .toList();
    return managers.isEmpty() ? eligible.stream().filter(candidate -> "ADMIN".equals(candidate.getRole())).toList()
        : managers;
  }

  public List<Account> replacementReviewers(StudentApplication item, SessionUser user) {
    boolean recovery = user.hasRole("ADMIN") && needsReviewerRecovery(item,
        item.getReviewerOverrideId() == null ? null
            : accounts.findByAccountId(item.getReviewerOverrideId()).orElse(null));
    return accounts.findByRoleInAndActiveTrueOrderByFullNameAsc(
        List.of("ADMIN", "DEPARTMENT_MANAGER")).stream()
        .filter(candidate -> eligibleReviewer(item, candidate)
            && (recovery || !Objects.equals(candidate.getAccountId(), user.accountId()))
            && !Objects.equals(candidate.getAccountId(), item.getRecusedReviewerId())
            && !events.existsByApplicationIdAndActionAndActorId(
                item.getApplicationId(), "RECUSED", candidate.getAccountId()))
        .toList();
  }

  @Transactional
  public void recuseReviewer(long id, Long replacementId, String reason, Long version, SessionUser user) {
    var item = lockAccessible(id, user);
    reason = clean(reason, 300);
    boolean recovery = user.hasRole("ADMIN") && needsReviewerRecovery(item,
        item.getReviewerOverrideId() == null ? null
            : accounts.findByAccountId(item.getReviewerOverrideId()).orElse(null));
    require(Objects.equals(version, item.getVersion()) && (recovery || canDecide(item, user))
            && ("APPROVAL_PENDING".equals(item.getStatus()) || item.getCorrectionReason() != null)
            && reason.length() >= 10,
        "Không thể đổi người duyệt. Kiểm tra lại trạng thái và lý do.",
        "Cannot change reviewers. Check the state and give a reason.");
    Account replacement = replacementReviewers(item, user).stream()
        .filter(candidate -> Objects.equals(candidate.getAccountId(), replacementId))
        .findFirst().orElseThrow(() -> new IllegalArgumentException("Người duyệt thay thế không hợp lệ."));
    item.setReviewerOverrideId(replacement.getAccountId());
    if (!recovery) item.setRecusedReviewerId(user.accountId());
    item.setUpdatedAt(LocalDateTime.now());
    applications.save(item);
    event(item, user, recovery ? "REVIEWER_RECOVERED" : "RECUSED", replacement.getFullName() + " · " + reason, true);
    notifyAccount(replacement.getAccountId(), item.getDisplayReference() + " · Được giao duyệt thay",
        "Mở hồ sơ để kiểm tra và quyết định.",
        (replacement.getRole().equals("ADMIN") ? "/admin" : "/staff") + "/applications/" + id);
  }

  @Transactional
  public void assign(long id, Long targetAccountId, String reason, SessionUser user) {
    var item = lockAccessible(id, user);
    boolean manager = user.hasRole("DEPARTMENT_MANAGER");
    boolean assignedStaff =
        user.hasRole("STAFF") && Objects.equals(item.getAssigneeId(), user.accountId());
    require(
        manager || user.hasRole("ADMIN") || assignedStaff,
        "Quản lý phòng ban hoặc nhân viên đang phụ trách mới được phân công/bàn giao.",
        "Only a department manager, administrator, or assigned processor can transfer an"
            + " application.");
    require(
        canAssign(item),
        "Hồ sơ này không thể phân công.",
        "This application cannot be assigned.");
    require(
        targetAccountId != null,
        "Chọn nhân viên nhận hồ sơ.",
        "Choose a staff member to receive the application.");
    reason = clean(reason, 300);
    Account target =
        accounts
            .findById(targetAccountId)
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
        target.getCampus() != null && item.getCampusId().equals(target.getCampus().getCampusId()),
        "Chỉ được giao cho nhân viên cùng cơ sở.",
        "Applications can only be assigned within the same campus.");
    String department = routingDepartment(item);
    require(
        department != null
            && target.getDepartment() != null
            && department.equalsIgnoreCase(target.getDepartment()),
        "Người nhận phải thuộc đúng phòng ban xử lý hồ sơ.",
        "The recipient must belong to the application’s department.");
    require(
        !manager || (user.department() != null && department.equalsIgnoreCase(user.department())),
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
    require(
        item.getPendingAssigneeId() == null && item.getPendingDepartment() == null,
        "Hồ sơ đang chờ xác nhận bàn giao.",
        "This application already has a pending handoff.");
    if (previousId != null) {
      item.setPendingAssigneeId(targetAccountId);
      item.setUpdatedAt(LocalDateTime.now());
      item.setHandoffDueAt(item.getUpdatedAt().plusHours(8));
      applications.save(item);
      event(item, user, "HANDOFF_REQUESTED", target.getFullName(), true);
      if (!reason.isBlank()) event(item, user, "NOTE", reason, true);
      notifyAccount(
          targetAccountId,
          item.getDisplayReference() + " · " + text.t("Mời nhận bàn giao", "Handoff invitation"),
          text.t("Mở hồ sơ để xác nhận nhận bàn giao.", "Open the application to accept the handoff."),
          "/staff/applications/" + id);
      return;
    }
    applyAssignment(item, target, user, reason);
  }

  public static boolean handoffExpired(StudentApplication item, LocalDateTime now) {
    return item.getPendingAssigneeId() != null && item.getHandoffDueAt() != null
        && !item.getHandoffDueAt().isAfter(now);
  }

  public static boolean canAssign(StudentApplication item) {
    return Set.of("SUBMITTED", "REVIEWING", "NEEDS_INFO").contains(item.getStatus());
  }

  @Transactional
  public void acceptHandoff(long id, SessionUser user) {
    var item = lockAccessible(id, user);
    require(
        canAssign(item) && !handoffExpired(item, LocalDateTime.now()) && user.hasRole("STAFF")
            && Objects.equals(item.getPendingAssigneeId(), user.accountId()),
        "Bạn không có lời mời nhận bàn giao hợp lệ.",
        "You do not have a valid handoff invitation.");
    Account target = accounts.findById(user.accountId()).orElseThrow();
    String department = routingDepartment(item);
    require(
        target.isActive() && "STAFF".equals(target.getRole())
            && target.getCampus() != null && item.getCampusId().equals(target.getCampus().getCampusId())
            && department != null && department.equalsIgnoreCase(target.getDepartment()),
        "Tài khoản không còn đủ điều kiện nhận hồ sơ.",
        "Your account is no longer eligible to receive the application.");
    applyAssignment(item, target, user, "");
  }

  public boolean hasUnavailableProcessor(StudentApplication item, Account processor) {
    return item.getAssigneeId() != null
        && Set.of("SUBMITTED", "REVIEWING", "NEEDS_INFO", "APPROVAL_PENDING").contains(item.getStatus())
        && (processor == null || !processor.isActive() || !"STAFF".equals(processor.getRole())
            || processor.getCampus() == null
            || !item.getCampusId().equals(processor.getCampus().getCampusId())
            || processor.getDepartment() == null
            || !processor.getDepartment().equalsIgnoreCase(routingDepartment(item)));
  }

  @Transactional
  public void recoverUnstaffed(long id, SessionUser user) {
    var item = lockAccessible(id, user);
    require(user.hasRole("ADMIN") || (user.hasRole("DEPARTMENT_MANAGER") && inRoutingDepartment(item, user)),
        "Chỉ quản lý được điều phối lại hồ sơ.", "Only managers may recover unstaffed applications.");
    require(item.getAssigneeId() != null
            && hasUnavailableProcessor(item, accounts.findByAccountId(item.getAssigneeId()).orElse(null)),
        "Hồ sơ không thuộc diện điều phối lại.", "This application does not need reassignment.");
    item.setAssigneeId(null);
    item.setAssignedAt(null);
    item.setPendingAssigneeId(null);
    item.setHandoffDueAt(null);
    item.setDecisionRequested(null);
    if (!"NEEDS_INFO".equals(item.getStatus())) {
      item.setStatus("SUBMITTED");
      item.setResultNote(null);
    }
    item.setUpdatedAt(LocalDateTime.now());
    applications.save(item);
    event(item, user, "REQUEUED", text.t(
        "Chuyển về hàng chờ do người phụ trách không còn đủ điều kiện xử lý.",
        "Requeued because the processor is no longer eligible."), false);
    notifyApplicationTeam(item, procedure(item.getProcedureId()));
  }

  @Transactional
  public void cancelHandoff(long id, Long expectedRecipient, SessionUser user) {
    var item = lockAccessible(id, user);
    require(
        expectedRecipient != null && expectedRecipient.equals(item.getPendingAssigneeId())
            && (Objects.equals(item.getAssigneeId(), user.accountId())
                || Objects.equals(expectedRecipient, user.accountId())
                || (user.hasRole("DEPARTMENT_MANAGER") && inRoutingDepartment(item, user))
                || user.hasRole("ADMIN")),
        "Lời mời bàn giao đã thay đổi hoặc bạn không có quyền hủy.",
        "The handoff invitation changed or you cannot cancel it.");
    item.setPendingAssigneeId(null);
    item.setHandoffDueAt(null);
    item.setUpdatedAt(LocalDateTime.now());
    applications.save(item);
    event(item, user, "HANDOFF_CANCELLED", "", true);
  }

  private void applyAssignment(
      StudentApplication item, Account target, SessionUser user, String reason) {
    Long previousId = item.getAssigneeId();
    Long targetAccountId = target.getAccountId();
    long id = item.getApplicationId();
    LocalDateTime now = LocalDateTime.now();
    item.setPendingAssigneeId(null);
    item.setHandoffDueAt(null);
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
        text.t("Được giao cho ", "Assigned to ") + target.getFullName() + ".",
        false);
    if (!reason.isBlank()) event(item, user, "NOTE", reason, true);
    notifyAccount(
        targetAccountId,
        item.getDisplayReference() + " · " + text.status(action),
        text.t("Bạn được phân công xử lý hồ sơ.", "You have been assigned this application."),
        "/staff/applications/" + id);
    if (transfer)
      notifyAccount(
          previousId,
          item.getDisplayReference() + " · " + text.t("Đã chuyển giao", "Transferred"),
          text.t("Hồ sơ đã được chuyển cho ", "The application was transferred to ")
              + target.getFullName()
              + ".",
          "/staff/workspace");
    notify(
        item.getStudentId(),
        item.getDisplayReference() + " · " + text.t("Đã phân công người phụ trách", "Processor assigned"),
        text.t("Người phụ trách: ", "Assigned processor: ") + target.getFullName() + ".",
        id);
  }

  private void event(
      StudentApplication item, SessionUser actor, String action, String note, boolean internal) {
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
                routingDepartment(item),
                List.of("STAFF", "DEPARTMENT_MANAGER"));
    if (recipients.isEmpty()) {
      recipients = accounts.findByRoleInAndActiveTrueOrderByFullNameAsc(List.of("ADMIN"));
    }
    String title =
        text.t("Hồ sơ mới chờ tiếp nhận ", "New application awaiting intake: ")
            + item.getDisplayReference();
    String body =
        text.t("Có hồ sơ ", "A new ")
            + definition.getTitle()
            + text.t(
                " đang chờ phòng ban tiếp nhận.", " application is awaiting department intake.");
    recipients.forEach(
        account -> notifyAccount(account.getAccountId(), title, body, "/staff/workspace"));
  }

  private void notifyReviewTeam(StudentApplication item) {
    String department = routingDepartment(item);
    if (department == null || department.isBlank()) return;
    String title =
        item.getDisplayReference() + " · " + text.t("Chờ quản lý duyệt", "Awaiting manager review");
    String body =
        text.t(
            "Nhân viên đã trình hồ sơ để quản lý phòng ban xem xét.",
            "The processor submitted this application for department manager review.");
    if (item.getReviewerOverrideId() != null) {
      var reviewer = accounts.findByAccountId(item.getReviewerOverrideId()).orElse(null);
      if (eligibleReviewer(item, reviewer)) {
        notifyAccount(reviewer.getAccountId(), title, body,
            ("ADMIN".equals(reviewer.getRole()) ? "/admin" : "/staff")
                + "/applications/" + item.getApplicationId());
      } else {
        accounts.findByRoleInAndActiveTrueOrderByFullNameAsc(List.of("ADMIN")).forEach(
            admin -> notifyAccount(admin.getAccountId(), item.getDisplayReference() + " · Cần điều phối duyệt",
                "Người duyệt thay không còn đủ điều kiện.", "/admin/applications/" + item.getApplicationId()));
      }
      return;
    }
    var reviewers = accounts
        .findByCampus_CampusIdAndDepartmentIgnoreCaseAndRoleInAndActiveTrueOrderByFullNameAsc(
            item.getCampusId(), department, List.of("DEPARTMENT_MANAGER"));
    if (reviewers.isEmpty()) {
      accounts.findByRoleInAndActiveTrueOrderByFullNameAsc(List.of("ADMIN")).forEach(
          admin -> notifyAccount(admin.getAccountId(), title, body,
              "/admin/applications/" + item.getApplicationId()));
      return;
    }
    reviewers.forEach(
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
  }

  private String clean(String value, int max) {
    String result = value == null ? "" : value.trim();
    require(
        result.length() <= max,
        "Nội dung vượt quá độ dài cho phép.",
        "Text exceeds the maximum allowed length.");
    return result;
  }

  public boolean requiresPurpose(ProcedureDefinition procedure) {
    return !procedure.isIdPhotoRequired() && ("phan-anh".equals(procedure.getProcedureId())
        || fields(procedure).stream().noneMatch(ProcedureField::required));
  }

  public boolean hasIdPhoto(long id) {
    return attachments.existsByApplicationIdAndAttachmentTypeAndContentTypeIn(
        id, "STUDENT", List.of("image/png", "image/jpeg"));
  }

  public List<ProcedureField> fields(ProcedureDefinition procedure) {
    if ("cap-the-lan-dau".equals(procedure.getProcedureId())) return List.of();
    if (procedure.getFieldsSpec() == null || procedure.getFieldsSpec().isBlank()) return List.of();
    return java.util.Arrays.stream(procedure.getFieldsSpec().split(";"))
        .map(line -> line.trim().split("\\|", -1))
        .filter(
            parts ->
                parts.length == 4
                    && parts[0].matches("[a-z][a-zA-Z0-9]{0,29}")
                    && Set.of("text", "number", "date").contains(parts[2]))
        .map(parts -> new ProcedureField(parts[0], parts[1], parts[2], parts[3].equals("required")))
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

  public static final class InvalidApplicationField extends IllegalArgumentException {
    private final String field;

    InvalidApplicationField(String field, String message) {
      super(message);
      this.field = field;
    }

    public String field() {
      return field;
    }
  }

  public record ProcedureField(String key, String label, String type, boolean required) {}

  private void require(boolean condition, String vi, String en) {
    if (!condition) throw new IllegalArgumentException(text.t(vi, en));
  }
}
