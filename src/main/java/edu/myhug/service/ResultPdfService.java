package edu.myhug.service;

import edu.myhug.domain.*;

import org.apache.pdfbox.pdmodel.*;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

@Service
public class ResultPdfService {
    @Value("${myhug.pdf.font:}")
    private String configuredFont;

    public byte[] createLearningDocument(String title, String owner, String body)
            throws IOException {
        try (var document = new PDDocument();
                var buffer = new ByteArrayOutputStream()) {
            var font = PDType0Font.load(document, fontPath().toFile());
            PDPageContentStream stream = null;
            float y = 0;
            try {
                for (String paragraph :
                        ("MYHUG · TRUNG TÂM HỌC LIỆU\n" + title + "\n" + owner + "\n\n" + body)
                                .split("\n", -1)) {
                    for (String row : wrap(paragraph, font, 11, 475)) {
                        if (stream == null || y < 65) {
                            if (stream != null) stream.close();
                            var page = new PDPage(PDRectangle.A4);
                            document.addPage(page);
                            stream = new PDPageContentStream(document, page);
                            y = 780;
                        }
                        stream.beginText();
                        stream.setFont(font, 11);
                        stream.setNonStrokingColor(.13f, .19f, .28f);
                        stream.newLineAtOffset(60, y);
                        stream.showText(row);
                        stream.endText();
                        y -= 18;
                    }
                }
            } finally {
                if (stream != null) stream.close();
            }
            document.getDocumentInformation().setTitle(title);
            document.getDocumentInformation().setAuthor(owner);
            document.save(buffer);
            return buffer.toByteArray();
        }
    }

    public byte[] create(StudentApplication item, Account student, ProcedureDefinition definition)
            throws IOException {
        try (var document = new PDDocument();
                var buffer = new ByteArrayOutputStream()) {
            var font = PDType0Font.load(document, fontPath().toFile());
            List<Line> lines = new ArrayList<>();
            lines.add(new Line("MYHUG CAMPUS", 21));
            lines.add(new Line("CỔNG DỊCH VỤ SINH VIÊN", 13));
            lines.add(new Line("VĂN BẢN MÔ PHỎNG - KHÔNG CÓ GIÁ TRỊ PHÁP LÝ", 9));
            lines.add(new Line("", 12));
            lines.add(new Line(definition.getTitle(), 18));
            lines.add(new Line("Mã kết quả: " + item.getReference(), 11));
            lines.add(
                    new Line(
                            "Ngày cập nhật: "
                                    + item.getUpdatedAt()
                                            .format(DateTimeFormatter.ofPattern("dd/MM/yyyy")),
                            11));
            lines.add(new Line("", 12));
            lines.add(new Line("Họ và tên: " + student.getFullName(), 12));
            lines.add(new Line("Mã số sinh viên: " + student.getStudentId(), 12));
            lines.add(new Line("Năm sinh: " + student.getBirthYear(), 12));
            lines.add(new Line("Đơn vị xử lý: " + definition.getDepartment(), 12));
            lines.add(new Line("", 12));
            lines.add(new Line("NỘI DUNG ĐỀ NGHỊ", 13));
            lines.add(new Line(item.getPurpose(), 12));
            lines.add(new Line("", 12));
            lines.add(new Line("KẾT QUẢ XỬ LÝ", 13));
            lines.add(new Line(item.getResultNote() == null ? "" : item.getResultNote(), 12));
            lines.add(new Line("", 12));
            lines.add(new Line("Đã duyệt trong hệ thống MyHug.", 11));
            lines.add(
                    new Line(
                            "Tài liệu chỉ dùng để trình diễn, không thay thế giấy tờ do nhà trường"
                                    + " phát hành.",
                            9));
            PDPageContentStream stream = null;
            float y = 0;
            try {
                for (Line line : lines) {
                    for (String row : wrap(line.text(), font, line.size(), 475)) {
                        if (stream == null || y < 65) {
                            if (stream != null) stream.close();
                            var page = new PDPage(PDRectangle.A4);
                            document.addPage(page);
                            stream = new PDPageContentStream(document, page);
                            y = 780;
                        }
                        stream.beginText();
                        stream.setFont(font, line.size());
                        stream.setNonStrokingColor(0.13f, 0.19f, 0.28f);
                        stream.newLineAtOffset(60, y);
                        stream.showText(row);
                        stream.endText();
                        y -= line.size() * 1.65f;
                    }
                }
            } finally {
                if (stream != null) stream.close();
            }
            document.getDocumentInformation().setTitle(definition.getTitle());
            document.getDocumentInformation().setAuthor("MyHug Campus");
            document.save(buffer);
            return buffer.toByteArray();
        }
    }

    private Path fontPath() throws IOException {
        List<Path> candidates = new ArrayList<>();
        if (configuredFont != null && !configuredFont.isBlank())
            candidates.add(Path.of(configuredFont));
        String windows = System.getenv("WINDIR");
        if (windows != null) candidates.add(Path.of(windows, "Fonts", "arial.ttf"));
        candidates.add(Path.of("/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf"));
        return candidates.stream()
                .filter(Files::isRegularFile)
                .findFirst()
                .orElseThrow(
                        () ->
                                new IOException(
                                        "Configure myhug.pdf.font with a Unicode TrueType font"
                                                + " path."));
    }

    private List<String> wrap(String text, PDType0Font font, float size, float width)
            throws IOException {
        var result = new ArrayList<String>();
        for (String paragraph : text.replaceAll("[\\p{Cntrl}&&[^\\n]]", " ").split("\\n", -1)) {
            StringBuilder line = new StringBuilder();
            for (int point : paragraph.codePoints().toArray()) {
                String character = new String(Character.toChars(point));
                try {
                    font.encode(character);
                } catch (IllegalArgumentException unsupportedGlyph) {
                    character = "?";
                }
                if (!line.isEmpty()
                        && font.getStringWidth(line + character) / 1000 * size > width) {
                    result.add(line.toString());
                    line.setLength(0);
                }
                line.append(character);
            }
            result.add(line.toString());
        }
        return result;
    }

    private record Line(String text, float size) {}
}
