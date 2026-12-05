package edu.myhug.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import edu.myhug.domain.Message;
import edu.myhug.domain.MessageAttachment;
import edu.myhug.repository.MessageAttachmentRepository;
import edu.myhug.repository.SupportCaseRepository;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

class MessageAttachmentServiceTest {
    @Test
    void acceptsMultipleWordExcelAndCsvFilesAndExtractsTextForGemini() {
        MessageAttachmentRepository repository = mock(MessageAttachmentRepository.class);
        MessageAttachmentService service =
                new MessageAttachmentService(repository, mock(SupportCaseRepository.class));
        var docx =
                new MockMultipartFile(
                        "attachments",
                        "guide.docx",
                        "application/octet-stream",
                        zip(
                                Map.of(
                                        "word/document.xml",
                                        "<document><body><p><r><t>Hồ sơ sinh"
                                                + " viên</t></r></p></body></document>")));
        var xlsx =
                new MockMultipartFile(
                        "attachments",
                        "grades.xlsx",
                        "application/octet-stream",
                        zip(
                                Map.of(
                                        "xl/workbook.xml",
                                        "<workbook/>",
                                        "xl/worksheets/sheet1.xml",
                                        "<worksheet><sheetData><row><c><v>8.5</v></c></row></sheetData></worksheet>")));
        var csv =
                new MockMultipartFile(
                        "attachments",
                        "schedule.csv",
                        "text/csv",
                        "Môn học,Phòng\nJAV203,A-201".getBytes(StandardCharsets.UTF_8));

        var parsed = service.save(new Message(), List.of(docx, xlsx, csv));

        assertEquals(3, parsed.size());
        assertEquals(
                "Hồ sơ sinh viên", new String(parsed.get(0).content(), StandardCharsets.UTF_8));
        assertTrue(new String(parsed.get(1).content(), StandardCharsets.UTF_8).contains("8.5"));
        assertEquals(
                "Môn học,Phòng\nJAV203,A-201",
                new String(parsed.get(2).content(), StandardCharsets.UTF_8));
        assertTrue(parsed.stream().allMatch(file -> "text/plain".equals(file.contentType())));
        var persisted = org.mockito.ArgumentCaptor.forClass(MessageAttachment.class);
        verify(repository, times(3)).save(persisted.capture());
        assertEquals(
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                persisted.getAllValues().get(0).getContentType());
        assertEquals(
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                persisted.getAllValues().get(1).getContentType());
        assertEquals("text/csv", persisted.getAllValues().get(2).getContentType());
    }

    @Test
    void rejectsMoreThanFiveFilesBeforePersistingAny() {
        MessageAttachmentRepository repository = mock(MessageAttachmentRepository.class);
        MessageAttachmentService service =
                new MessageAttachmentService(repository, mock(SupportCaseRepository.class));
        var file =
                new MockMultipartFile(
                        "attachments",
                        "note.txt",
                        "text/plain",
                        "Hello".getBytes(StandardCharsets.UTF_8));

        assertThrows(
                IllegalArgumentException.class,
                () -> service.save(new Message(), List.of(file, file, file, file, file, file)));
        verify(repository, never()).save(any());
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
