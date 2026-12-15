package edu.myhug.service;

import edu.myhug.domain.*;
import edu.myhug.repository.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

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
        "Phòng công tác sinh viên",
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
        "Phòng công tác sinh viên",
        7);
    seed(
        "gia-han",
        "Gia hạn đóng học phí",
        "Tài chính",
        "Đề nghị gia hạn và trình bày kế hoạch hoàn thành nghĩa vụ học phí.",
        "Đơn đề nghị gia hạn;Tài liệu liên quan đến hoàn cảnh",
        "Phòng công tác sinh viên",
        3);
    seed(
        "phuc-khao",
        "Đề nghị phúc khảo",
        "Khảo thí",
        "Ghi rõ môn học, kỳ thi và nội dung cần kiểm tra lại theo hướng dẫn mô phỏng.",
        "Thông tin kết quả môn học;Đơn đề nghị phúc khảo",
        "Phòng công tác sinh viên",
        5);
    seed(
        "phan-anh",
        "Phản ánh chất lượng dịch vụ",
        "Góp ý",
        "Gửi phản ánh về cơ sở vật chất hoặc trải nghiệm dịch vụ, kèm bằng chứng để xác" + " minh.",
        "Ảnh hoặc tài liệu mô tả sự việc",
        "Phòng công tác sinh viên",
        3);
    seed("xac-nhan-thuc-tap", "Xin giấy giới thiệu thực tập", "Giấy tờ",
        "Đề nghị cấp giấy giới thiệu gửi đơn vị tiếp nhận thực tập.",
        "Tên và địa chỉ đơn vị;Thời gian dự kiến thực tập", "Phòng công tác sinh viên", 3);
    seed("cap-ban-sao", "Xin bản sao giấy tờ đã cấp", "Giấy tờ",
        "Ghi rõ giấy tờ đã cấp và mục đích xin lại bản sao.",
        "Mã hồ sơ cũ nếu còn;Thông tin về giấy tờ cần sao", "Phòng công tác sinh viên", 3);
    seed("dieu-chinh-thong-tin", "Điều chỉnh thông tin sinh viên", "Hồ sơ cá nhân",
        "Gửi thông tin đang sai và nội dung đề nghị cập nhật.",
        "Giấy tờ chứng minh thông tin đúng;Mô tả nội dung cần điều chỉnh",
        "Phòng công tác sinh viên", 5);
    seed("xac-nhan-sinh-hoat", "Xin xác nhận tham gia hoạt động", "Giấy tờ",
        "Đề nghị xác nhận cho hoạt động sinh viên đã tham gia.",
        "Tên hoạt động và ngày tham gia;Minh chứng nếu có", "Phòng công tác sinh viên", 3);
    seed("ho-tro-hoc-bong", "Đề nghị hỗ trợ học bổng", "Hỗ trợ sinh viên",
        "Gửi thông tin để nhà trường xem xét và hướng dẫn chương trình hỗ trợ phù hợp.",
        "Thông tin chương trình đề nghị;Minh chứng theo yêu cầu của chương trình",
        "Phòng công tác sinh viên", 5);
    seed("xac-nhan-thu-phi", "Xin xác nhận khoản đã đóng", "Tài chính",
        "Đề nghị xác nhận khoản thanh toán để bổ sung hồ sơ.",
        "Ngày và khoản thanh toán;Biên nhận hoặc mã giao dịch nếu có", "Phòng công tác sinh viên", 3);
    seed("xac-nhan-du-thi", "Xin xác nhận đã dự thi", "Khảo thí",
        "Cung cấp thông tin để bộ phận khảo thí đối chiếu ca thi.",
        "Tên môn và ngày thi;Thông tin ca thi nếu có", "Phòng công tác sinh viên", 3);
    seed("ho-tro-tai-khoan", "Yêu cầu hỗ trợ tài khoản sinh viên", "Hỗ trợ sinh viên",
        "Mô tả tình trạng đăng nhập hoặc lỗi sử dụng tài khoản trường.",
        "Tên đăng nhập;Thông báo lỗi nếu có. Không gửi mật khẩu.",
        "Phòng công tác sinh viên", 2);
    seedAdditionalStudentServices();
    seedWorkflowGuides();
    fields(
        "xac-nhan",
        "destination|Nơi nhận xác nhận|text|required;copies|Số bản cần" + " cấp|number|required");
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
        accounts.findByRoleInAndActiveTrueOrderByFullNameAsc(List.of("STAFF", "SUPERVISOR"))) {
      if (staff.getCampus() == null) continue;
      for (int day = 1; day <= 4; day++)
        for (int hour : new int[] {9, 10, 14}) {
          LocalDateTime start = LocalDate.now().plusDays(day).atTime(hour, 0);
          if (slots.existsByStaffIdAndStartsAt(staff.getAccountId(), start)) continue;
          var slot = new AppointmentSlot();
          slot.setStaffId(staff.getAccountId());
          slot.setCampusId(staff.getCampus().getCampusId());
          slot.setAdvisorName(staff.getFullName());
          slot.setTopic("Thủ tục và hỗ trợ sinh viên");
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
      if (!p.isActive()) continue;
      String slug = "thu-tuc-" + p.getProcedureId();
      saveGuide(slug, p.getTitle(), p.getCategory(),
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
    }
  }

  private void seedAdditionalStudentServices() {
    studentProcedure("thu-tuc-khac", "Thủ tục khác", "Hỗ trợ sinh viên",
        "Dùng khi chưa tìm thấy thủ tục phù hợp. Ghi rõ lý do, nội dung cần hỗ trợ và kết quả mong muốn.",
        "Giấy tờ liên quan nếu có", 3, "");
    studentProcedure("xac-nhan-vay-von", "Xác nhận sinh viên để vay vốn", "Giấy tờ",
        "Xin giấy xác nhận theo mục đích vay vốn học tập. Ghi tên đơn vị sẽ tiếp nhận giấy.",
        "Mẫu xác nhận của đơn vị cho vay nếu có;Thông tin nơi nhận", 3,
        "recipient|Đơn vị nhận giấy|text|required;copies|Số bản|number|required");
    studentProcedure("xac-nhan-tam-hoan-nvqs", "Xác nhận đang học để bổ sung hồ sơ nghĩa vụ quân sự",
        "Giấy tờ", "Xin giấy xác nhận tình trạng đang học để nộp cho cơ quan tiếp nhận.",
        "Thông tin cơ quan tiếp nhận;Giấy yêu cầu xác nhận nếu có", 3,
        "recipient|Cơ quan nhận giấy|text|required;copies|Số bản|number|required");
    seed("xac-nhan-uu-dai-di-lai", "Xác nhận sinh viên để đăng ký ưu đãi đi lại",
        "Giấy tờ", "Xin xác nhận để nộp cho đơn vị vận tải hoặc đơn vị phát hành thẻ.",
        "Mẫu xác nhận của đơn vị vận tải nếu có", "Phòng công tác sinh viên", 2);
    procedures.findById("xac-nhan-uu-dai-di-lai")
        .filter(p -> "operator|Đơn vị tiếp nhận|text|required".equals(p.getFieldsSpec()))
        .ifPresent(p -> {
          p.setFieldsSpec(null);
          if ("Tên đơn vị tiếp nhận;Mẫu xác nhận của đơn vị nếu có".equals(p.getRequirements())) {
            p.setRequirements("Mẫu xác nhận của đơn vị vận tải nếu có");
          }
          procedures.save(p);
          articles.findFirstBySlugOrderByVersionNoDesc("thu-tuc-xac-nhan-uu-dai-di-lai")
              .filter(a -> "Hướng dẫn MyHug · dữ liệu mô phỏng".equals(a.getSourceLabel())
                  && a.getBody().contains("\n• Tên đơn vị tiếp nhận\n"))
              .ifPresent(a -> {
                a.setBody(a.getBody().replace("\n• Tên đơn vị tiếp nhận\n", "\n"));
                articles.save(a);
              });
        });
    studentProcedure("xac-nhan-hoat-dong-tinh-nguyen", "Xác nhận giờ tham gia tình nguyện",
        "Hoạt động sinh viên", "Đề nghị đối chiếu thời lượng tham gia chương trình tình nguyện.",
        "Tên chương trình;Minh chứng tham gia hoặc thông tin người phụ trách chương trình nếu có", 3,
        "program|Tên chương trình|text|required;activityDate|Ngày tham gia|date|required;hours|Số giờ|number|required");
    studentProcedure("ho-tro-kho-khan-dot-xuat", "Đề nghị hỗ trợ khó khăn đột xuất", "Hỗ trợ sinh viên",
        "Mô tả nhu cầu hỗ trợ và hình thức liên hệ để được hướng dẫn hồ sơ phù hợp.",
        "Mô tả ngắn tình huống;Minh chứng liên quan nếu được yêu cầu", 3,
        "need|Nội dung cần hỗ trợ|text|required;contactMethod|Cách liên hệ thuận tiện|text|required");
    studentProcedure("ho-tro-tiep-can-dich-vu", "Đề nghị hỗ trợ tiếp cận dịch vụ", "Hỗ trợ sinh viên",
        "Đề nghị hình thức phục vụ phù hợp khi sử dụng quầy, lịch tư vấn hoặc biểu mẫu trực tuyến.",
        "Tên dịch vụ và phương án hỗ trợ mong muốn", 3,
        "service|Dịch vụ cần sử dụng|text|required;adjustment|Hỗ trợ mong muốn|text|required");
    studentProcedure("bao-that-lac", "Báo thất lạc đồ dùng tại cơ sở", "Đời sống sinh viên",
        "Thông báo thời gian, khu vực và đặc điểm đồ dùng để bộ phận phụ trách đối chiếu.",
        "Mô tả đồ dùng;Ảnh nhận dạng nếu có", 2,
        "area|Khu vực thất lạc|text|required;lostDate|Ngày thất lạc|date|required;item|Đồ dùng thất lạc|text|required");
    studentProcedure("tra-lai-do-nhat-duoc", "Bàn giao đồ nhặt được", "Đời sống sinh viên",
        "Ghi nhận đồ nhặt được và địa điểm bàn giao để bộ phận phụ trách liên hệ.",
        "Mô tả đồ dùng;Thời gian và vị trí nhặt được", 2,
        "area|Vị trí nhặt được|text|required;foundDate|Ngày nhặt được|date|required;item|Đồ dùng nhặt được|text|required");
    studentProcedure("cap-the-lan-dau", "Đề nghị cấp thẻ sinh viên lần đầu", "Giấy tờ",
        "Dành cho sinh viên chưa nhận thẻ lần đầu hoặc cần kiểm tra tình trạng cấp thẻ.",
        "Mã sinh viên;Ảnh chân dung nếu bộ phận tiếp nhận yêu cầu", 5,
        "cohort|Khóa hoặc lớp|text|required;photoIssue|Thông tin ảnh hoặc tình trạng nhận thẻ|text|optional");
    studentProcedure("ho-tro-bao-hiem-y-te", "Hỗ trợ tra soát thông tin bảo hiểm y tế",
        "Hỗ trợ sinh viên", "Đề nghị kiểm tra thông tin tham gia hoặc hướng dẫn đầu mối xử lý.",
        "Nội dung cần tra soát;Minh chứng đã che thông tin không liên quan nếu có", 5,
        "issue|Nội dung tra soát|text|required;period|Thời gian liên quan|text|optional");
  }

  private void studentProcedure(String id, String title, String category, String description,
      String requirements, int days, String fieldSpec) {
    seed(id, title, category, description, requirements, "Phòng công tác sinh viên", days);
    fields(id, fieldSpec);
  }

  private void seedWorkflowGuides() {
    guide("huong-dan-nop-va-theo-doi-ho-so", "Cách nộp và theo dõi hồ sơ",
        "Chọn Thủ tục trực tuyến, điền thông tin, chọn cách nhận rồi bấm Nộp hồ sơ. "
            + "Lưu bản nháp chưa gửi cho nhân viên. Mở Hồ sơ của tôi để xem người phụ trách và cập nhật.");
    guide("huong-dan-bo-sung-ho-so", "Bổ sung giấy tờ online hoặc tại quầy",
        "Mở hồ sơ có trạng thái Cần bổ sung để xem mục còn thiếu. Điền hoặc tải giấy tờ trên hồ sơ đó, "
            + "rồi nộp lại. Nếu mang giấy đến quầy, đưa mã HS và mã sinh viên để nhân viên ghi nhận.");
    guide("huong-dan-theo-doi-chuyen-phong", "Theo dõi hồ sơ khi chuyển phòng",
        "Hồ sơ giữ nguyên mã HS. Phòng gửi vẫn phụ trách trong lúc chờ phòng nhận xác nhận. "
            + "Xem mục lịch sử hồ sơ để biết khi nào phòng mới đã nhận.");
    guide("huong-dan-nhan-ket-qua", "Nhận kết quả trực tuyến hoặc tại quầy",
        "Mở Kết quả & giấy tờ để xem tài liệu đã phát hành. Nếu chọn nhận tại quầy, "
            + "kiểm tra hồ sơ đã sẵn sàng và mang theo mã HS cùng thông tin để đối chiếu.");
    guide("huong-dan-dinh-chinh-giay", "Đính chính giấy đã cấp",
        "Mở đúng hồ sơ đã duyệt và chọn Gửi yêu cầu đính chính. Nêu nội dung đang sai và nội dung đúng. "
            + "Khi bản thay thế được phát hành, tải bản mới từ hồ sơ gốc.");
    guide("huong-dan-ho-tro-hay-thu-tuc", "Khi nào tạo yêu cầu hỗ trợ, khi nào nộp thủ tục?",
        "Dùng Yêu cầu hỗ trợ để hỏi hoặc phản ánh. Nếu cần nhà trường cấp giấy tờ hay ghi nhận một đề nghị "
            + "chính thức, chọn thủ tục tương ứng. Nếu đã có mã HS, ghi mã đó khi trao đổi với nhân viên.");
  }

  private void guide(String slug, String title, String body) {
    saveGuide(slug, title, "Sử dụng dịch vụ", body);
  }

  private void saveGuide(String slug, String title, String topic, String body) {
    if (articles.findFirstBySlugOrderByVersionNoDesc(slug).isPresent()) return;
    var article = new KnowledgeArticle();
    article.setSlug(slug);
    article.setTitle(title);
    article.setTopic(topic);
    article.setBody(body);
    article.setSourceLabel("Hướng dẫn MyHug · dữ liệu mô phỏng");
    article.setEffectiveFrom(LocalDate.now());
    article.setUpdatedAt(LocalDateTime.now());
    articles.save(article);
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
    p.setActive(!java.util.Set.of("bao-luu", "gia-han", "phuc-khao",
        "xac-nhan-thu-phi", "xac-nhan-du-thi").contains(id));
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
    var student = accounts.findByUsernameIgnoreCase("an.demo").orElse(null);
    var academicStaff = accounts.findByUsernameIgnoreCase("nam.demo").orElse(null);
    var affairsStaff =
        accounts.findByUsernameIgnoreCase("tram.demo").orElse(academicStaff);
    var financeStaff =
        accounts.findByUsernameIgnoreCase("khang.demo").orElse(academicStaff);
    var examStaff = accounts.findByUsernameIgnoreCase("linh.demo").orElse(academicStaff);
    var manager = accounts.findByUsernameIgnoreCase("thu.demo").orElse(null);
    if (student == null || academicStaff == null || manager == null || student.getCampus() == null) {
      return;
    }
    var existing = applications.findByStudentIdOrderByUpdatedAtDesc(student.getAccountId());
    sample(
        existing,
        student,
        affairsStaff,
        manager,
        "MH-DEMO-HS-001",
        "cap-lai-the",
        "DRAFT",
        "Đề nghị cấp lại thẻ sinh viên bị hỏng.",
        "Thẻ bị mờ thông tin, cần cấp lại để sử dụng tại thư viện và khi làm thủ tục.",
        "{\"reason\":\"Thẻ bị hỏng\",\"lostDate\":\"" + LocalDate.now().minusDays(2) + "\"}",
        null);
    sample(
        existing,
        student,
        financeStaff,
        manager,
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
        manager,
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
        manager,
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
        manager,
        "MH-DEMO-HS-005",
        "bao-luu",
        "APPROVAL_PENDING",
        "Đề nghị bảo lưu kết quả học tập trong một học kỳ.",
        "Em đề nghị bảo lưu kết quả học tập trong học kỳ Spring 2027 theo tình huống mô"
            + " phỏng.",
        "{\"semester\":\"Spring 2027\",\"returnDate\":\"" + LocalDate.now().plusMonths(8) + "\"}",
        "Nhân viên đã đối chiếu thông tin và đề xuất chấp thuận. Chờ quản lý phòng đào tạo"
            + " rà soát quyết định cuối cùng.");
    String note = "Lịch mẫu MyHug: trao đổi về thủ tục và kế hoạch học tập.";
    ensureUpcomingSampleAppointment(student, note);
  }

  void ensureUpcomingSampleAppointment(Account student, String note) {
    LocalDateTime now = LocalDateTime.now();
    List<StudentAppointment> sampleAppointments =
        appointments.findByStudentIdOrderByCreatedAtDesc(student.getAccountId()).stream()
            .filter(appointment -> note.equals(appointment.getNote()))
            .toList();
    boolean hasUpcomingSample =
        sampleAppointments.stream()
            .filter(appointment -> "BOOKED".equals(appointment.getStatus()))
            .map(
                appointment ->
                    appointment.getSlotId() == null
                        ? null
                        : slots.findById(appointment.getSlotId()).orElse(null))
            .anyMatch(
                slot ->
                    slot != null
                        && slot.isActive()
                        && slot.getStartsAt() != null
                        && slot.getStartsAt().isAfter(now));
    if (hasUpcomingSample) return;

    var nextSlot =
        slots
            .findByCampusIdAndActiveTrueAndStartsAtAfterOrderByStartsAtAsc(
                student.getCampus().getCampusId(), now)
            .stream()
            .filter(slot -> !appointments.existsBySlotIdAndStatus(slot.getSlotId(), "BOOKED"))
            .findFirst()
            .orElse(null);
    if (nextSlot == null) return;

    var existingBooking =
        sampleAppointments.stream()
            .filter(appointment -> "BOOKED".equals(appointment.getStatus()))
            .findFirst();
    if (existingBooking.isPresent()) {
      StudentAppointment appointment = existingBooking.get();
      appointment.setSlotId(nextSlot.getSlotId());
      appointments.save(appointment);
      return;
    }

    var appointment = new StudentAppointment();
    appointment.setStudentId(student.getAccountId());
    appointment.setSlotId(nextSlot.getSlotId());
    appointment.setTopic("Tư vấn thủ tục và kế hoạch học tập");
    appointment.setNote(note);
    appointment.setMode("CAMPUS");
    appointment.setStatus("BOOKED");
    appointment.setCreatedAt(now);
    appointments.save(appointment);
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
            outcome == null ? "Hồ sơ đã được tiếp nhận trong hệ thống mô phỏng." : outcome);
        next.setCreatedAt(now);
        events.save(next);
      }
    }
  }

  private void seedExampleDocuments() {
    var student = accounts.findByUsernameIgnoreCase("an.demo").orElse(null);
    if (student == null) return;
    for (var item : applications.findByStudentIdOrderByUpdatedAtDesc(student.getAccountId())) {
      if (!item.getReference().startsWith("MH-DEMO-HS-") || item.getStatus().equals("DRAFT"))
        continue;
      if (events.findByApplicationIdOrderByCreatedAtAscEventIdAsc(item.getApplicationId()).stream()
          .anyMatch(e -> e.getAction().equals("UPLOAD"))) continue;
      var definition = new ProcedureDefinition();
      definition.setTitle("Tài liệu minh họa hồ sơ sinh viên");
      definition.setDepartment("MyHug · dữ liệu demo");
      var example = new StudentApplication();
      example.setReference(item.getReference() + "-DOC");
      example.setUpdatedAt(item.getCreatedAt());
      example.setPurpose("Tài liệu minh họa dùng để kiểm tra quy trình đính kèm và xem xét hồ sơ.");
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
            "Cannot create the fictional demo attachment. Check the configured PDF" + " font.",
            error);
      }
    }
  }
}
