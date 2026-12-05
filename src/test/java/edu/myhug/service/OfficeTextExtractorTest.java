package edu.myhug.service;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

class OfficeTextExtractorTest {
    @Test
    void extractsDocxParagraphsForAssistantContext() {
        byte[] docx =
                zip(
                        Map.of(
                                "word/document.xml",
                                "<document><body><p><r><t>Xin chào sinh"
                                        + " viên</t></r></p><p><r><t>Hướng dẫn đăng"
                                        + " ký</t></r></p></body></document>"));

        assertTrue(OfficeTextExtractor.isOpenXml("huong-dan.docx", docx));
        assertEquals(
                "Xin chào sinh viên\nHướng dẫn đăng ký",
                OfficeTextExtractor.extract("huong-dan.docx", docx));
    }

    @Test
    void extractsSpreadsheetRowsAndResolvesSharedStrings() {
        byte[] xlsx =
                zip(
                        Map.of(
                                "xl/workbook.xml", "<workbook/>",
                                "xl/worksheets/sheet1.xml",
                                        "<worksheet><sheetData><row><c"
                                            + " t=\"s\"><v>0</v></c><c><v>8.5</v></c></row></sheetData></worksheet>",
                                "xl/sharedStrings.xml", "<sst><si><t>Môn học</t></si></sst>"));

        assertTrue(OfficeTextExtractor.isOpenXml("diem.xlsx", xlsx));
        assertTrue(OfficeTextExtractor.extract("diem.xlsx", xlsx).contains("Môn học\t8.5"));
    }

    @Test
    void readsCsvAsTextWithoutTreatingItAsZip() {
        byte[] csv = "Môn học,Điểm\nJAV203,8.5".getBytes(StandardCharsets.UTF_8);

        assertEquals("Môn học,Điểm\nJAV203,8.5", OfficeTextExtractor.extract("bang-diem.csv", csv));
    }

    @Test
    void rejectsRenamedNonOfficeZip() {
        assertFalse(
                OfficeTextExtractor.isOpenXml(
                        "not-really.docx", zip(Map.of("readme.txt", "hello"))));
    }

    private byte[] zip(Map<String, String> entries) {
        try {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            try (ZipOutputStream zip = new ZipOutputStream(output, StandardCharsets.UTF_8)) {
                for (var entry : entries.entrySet()) {
                    zip.putNextEntry(new ZipEntry(entry.getKey()));
                    zip.write(entry.getValue().getBytes(StandardCharsets.UTF_8));
                    zip.closeEntry();
                }
            }
            return output.toByteArray();
        } catch (Exception error) {
            throw new AssertionError("Could not create Office test document", error);
        }
    }
}
