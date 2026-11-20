package edu.timeless.service;

import static org.junit.jupiter.api.Assertions.*;
import java.time.LocalDateTime;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import edu.timeless.domain.*;

class ResultPdfServiceTest {
    @Test void exportedResultEmbedsVietnameseTextAndDemoNotice() throws Exception {
        var student = new Account(); student.setFullName("Nguyễn Minh An"); student.setStudentId("SV20260001"); student.setBirthYear((short) 2004);
        var item = new StudentApplication(); item.setReference("TL-TEST-PDF"); item.setUpdatedAt(LocalDateTime.now());
        item.setPurpose("Xin giấy xác nhận đang theo học."); item.setResultNote("Hồ sơ đã được kiểm tra và chấp thuận trong bản mô phỏng.");
        var procedure = new ProcedureDefinition(); procedure.setTitle("Giấy xác nhận sinh viên"); procedure.setDepartment("Phòng đào tạo");
        byte[] bytes = new ResultPdfService().create(item, student, procedure);
        assertTrue(bytes.length > 1000);
        try (var document = Loader.loadPDF(bytes)) {
            String text = new PDFTextStripper().getText(document);
            assertTrue(text.contains("Nguyễn Minh An"));
            assertTrue(text.contains("Giấy xác nhận sinh viên"));
            assertTrue(text.contains("KHÔNG CÓ GIÁ TRỊ PHÁP LÝ"));
            assertTrue(text.contains("TL-TEST-PDF"));
            assertEquals(1, document.getNumberOfPages());
        }
    }
}
