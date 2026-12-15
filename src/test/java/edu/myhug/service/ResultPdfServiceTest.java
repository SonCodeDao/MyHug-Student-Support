package edu.myhug.service;

import static org.junit.jupiter.api.Assertions.*;

import edu.myhug.domain.*;
import java.time.LocalDateTime;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;

class ResultPdfServiceTest {
  @Test
  void learningDocumentDownloadsPreserveVietnameseAcrossPages() throws Exception {
    byte[] bytes =
        new ResultPdfService()
            .createLearningDocument(
                "Java nâng cao · Học liệu MyHug",
                "Trung tâm học liệu",
                "Phòng học và tài liệu của trường giả định.\n".repeat(130));
    try (var document = Loader.loadPDF(bytes)) {
      var text = new PDFTextStripper().getText(document);
      assertTrue(document.getNumberOfPages() > 1);
      assertTrue(text.contains("Trung tâm học liệu"));
      assertTrue(text.contains("Phòng học và tài liệu"));
    }
  }

  @Test
  void exportedResultEmbedsVietnameseTextAndResultHeading() throws Exception {
    var student = new Account();
    student.setFullName("Nguyễn Minh An");
    student.setStudentId("SV20260001");
    student.setBirthYear((short) 2004);
    var item = new StudentApplication();
    item.setReference("MH-TEST-PDF");
    item.setUpdatedAt(LocalDateTime.now());
    item.setPurpose("Xin giấy xác nhận đang theo học.");
    item.setResultNote("Hồ sơ đã được kiểm tra và chấp thuận trong bản mô phỏng.");
    var procedure = new ProcedureDefinition();
    procedure.setTitle("Giấy xác nhận sinh viên");
    procedure.setDepartment("Phòng đào tạo");
    var attribution = new ApplicationService.ResultAttribution("Trần Hoàng Nam", "Lê Thu Phương");
    byte[] bytes = new ResultPdfService().create(item, student, procedure, attribution);
    assertTrue(bytes.length > 1000);
    try (var document = Loader.loadPDF(bytes)) {
      String text = new PDFTextStripper().getText(document);
      assertTrue(text.contains("Nguyễn Minh An"));
      assertTrue(text.contains("Giấy xác nhận sinh viên"));
      assertTrue(text.contains("BẢN TRÍCH XUẤT KẾT QUẢ"));
      assertTrue(text.contains("MH-TEST-PDF"));
      assertTrue(text.contains("Phòng Công tác Sinh viên"));
      assertTrue(text.contains("Người xử lý: Trần Hoàng Nam"));
      assertTrue(text.contains("Người trả kết quả cuối cùng: Lê Thu Phương"));
      assertEquals(1, document.getNumberOfPages());
    }
  }
}
