package edu.myhug.service;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

/**
 * Extracts readable text from the modern Office Open XML formats before they are sent to Gemini.
 */
final class OfficeTextExtractor {
    private static final int MAX_EXPANDED_BYTES = 12 * 1024 * 1024;
    private static final int MAX_EXTRACTED_CHARS = 100_000;

    private OfficeTextExtractor() {}

    static boolean isOpenXml(String filename, byte[] content) {
        if (content == null
                || content.length < 4
                || content[0] != 'P'
                || content[1] != 'K'
                || content[2] != 3
                || content[3] != 4) return false;
        try {
            Map<String, byte[]> entries = unzip(content);
            String extension = extension(filename);
            return switch (extension) {
                case "docx" -> entries.containsKey("word/document.xml");
                case "xlsx" ->
                        entries.containsKey("xl/workbook.xml")
                                && entries.keySet().stream()
                                        .anyMatch(
                                                name ->
                                                        name.matches(
                                                                "xl/worksheets/sheet\\d+\\.xml"));
                case "pptx" ->
                        entries.containsKey("ppt/presentation.xml")
                                && entries.keySet().stream()
                                        .anyMatch(
                                                name -> name.matches("ppt/slides/slide\\d+\\.xml"));
                default -> false;
            };
        } catch (IOException | IllegalArgumentException invalid) {
            return false;
        }
    }

    static String extract(String filename, byte[] content) {
        String extension = extension(filename);
        try {
            if (extension.equals("csv")) {
                String csv = new String(content, StandardCharsets.UTF_8).strip();
                return csv.length() > MAX_EXTRACTED_CHARS
                        ? csv.substring(0, MAX_EXTRACTED_CHARS)
                                + "\n[Đã lược bớt phần nội dung còn lại.]"
                        : csv;
            }
            Map<String, byte[]> entries = unzip(content);
            String extracted =
                    switch (extension) {
                        case "docx" -> paragraphs(entries.get("word/document.xml"), "t");
                        case "xlsx" -> spreadsheet(entries);
                        case "pptx" -> slides(entries);
                        default ->
                                throw new IllegalArgumentException(
                                        "Định dạng Office chưa được hỗ trợ.");
                    };
            String trimmed = extracted == null ? "" : extracted.strip();
            return trimmed.length() > MAX_EXTRACTED_CHARS
                    ? trimmed.substring(0, MAX_EXTRACTED_CHARS)
                            + "\n[Đã lược bớt phần nội dung còn lại.]"
                    : trimmed;
        } catch (IOException | XMLStreamException invalid) {
            throw new IllegalArgumentException(
                    "Không đọc được nội dung tệp Office. Hãy lưu lại dưới dạng .docx, .xlsx hoặc"
                            + " .pptx rồi thử lại.");
        }
    }

    private static String paragraphs(byte[] xml, String textElement) throws XMLStreamException {
        if (xml == null) return "";
        XMLStreamReader reader = reader(xml);
        StringBuilder out = new StringBuilder();
        boolean inParagraph = false;
        while (reader.hasNext()) {
            int event = reader.next();
            if (event == XMLStreamConstants.START_ELEMENT) {
                if (reader.getLocalName().equals("p")) inParagraph = true;
                else if (inParagraph && reader.getLocalName().equals(textElement))
                    out.append(reader.getElementText());
                else if (inParagraph && reader.getLocalName().equals("tab")) out.append('\t');
                else if (inParagraph && reader.getLocalName().equals("br")) out.append('\n');
            } else if (event == XMLStreamConstants.END_ELEMENT
                    && reader.getLocalName().equals("p")
                    && inParagraph) {
                out.append('\n');
                inParagraph = false;
            }
        }
        reader.close();
        return out.toString();
    }

    private static String spreadsheet(Map<String, byte[]> entries) throws XMLStreamException {
        List<String> shared = sharedStrings(entries.get("xl/sharedStrings.xml"));
        StringBuilder out = new StringBuilder();
        List<String> sheets =
                entries.keySet().stream()
                        .filter(name -> name.matches("xl/worksheets/sheet\\d+\\.xml"))
                        .sorted(Comparator.comparingInt(OfficeTextExtractor::sheetNumber))
                        .toList();
        for (String sheet : sheets) {
            if (!out.isEmpty()) out.append("\n\n");
            out.append("[ Trang tính ").append(sheetNumber(sheet)).append(" ]\n");
            XMLStreamReader reader = reader(entries.get(sheet));
            boolean inCell = false;
            String cellType = "";
            StringBuilder cell = new StringBuilder();
            List<String> row = new ArrayList<>();
            while (reader.hasNext()) {
                int event = reader.next();
                if (event == XMLStreamConstants.START_ELEMENT) {
                    String name = reader.getLocalName();
                    if (name.equals("row")) row = new ArrayList<>();
                    else if (name.equals("c")) {
                        inCell = true;
                        cell.setLength(0);
                        cellType = reader.getAttributeValue(null, "t");
                    } else if (inCell && (name.equals("v") || name.equals("t"))) {
                        cell.append(reader.getElementText());
                    }
                } else if (event == XMLStreamConstants.END_ELEMENT) {
                    String name = reader.getLocalName();
                    if (name.equals("c") && inCell) {
                        String value = cell.toString();
                        if ("s".equals(cellType) && !value.isBlank()) {
                            try {
                                int index = Integer.parseInt(value);
                                value =
                                        index >= 0 && index < shared.size()
                                                ? shared.get(index)
                                                : value;
                            } catch (NumberFormatException ignored) {
                            }
                        }
                        row.add(value);
                        inCell = false;
                    } else if (name.equals("row")) {
                        if (row.stream().anyMatch(value -> !value.isBlank()))
                            out.append(String.join("\t", row)).append('\n');
                    }
                }
            }
            reader.close();
        }
        return out.toString();
    }

    private static List<String> sharedStrings(byte[] xml) throws XMLStreamException {
        if (xml == null) return List.of();
        List<String> values = new ArrayList<>();
        XMLStreamReader reader = reader(xml);
        boolean inItem = false;
        StringBuilder item = new StringBuilder();
        while (reader.hasNext()) {
            int event = reader.next();
            if (event == XMLStreamConstants.START_ELEMENT) {
                if (reader.getLocalName().equals("si")) {
                    inItem = true;
                    item.setLength(0);
                } else if (inItem && reader.getLocalName().equals("t"))
                    item.append(reader.getElementText());
            } else if (event == XMLStreamConstants.END_ELEMENT
                    && reader.getLocalName().equals("si")
                    && inItem) {
                values.add(item.toString());
                inItem = false;
            }
        }
        reader.close();
        return values;
    }

    private static String slides(Map<String, byte[]> entries) throws XMLStreamException {
        StringBuilder out = new StringBuilder();
        List<String> names =
                entries.keySet().stream()
                        .filter(name -> name.matches("ppt/slides/slide\\d+\\.xml"))
                        .sorted(Comparator.comparingInt(OfficeTextExtractor::slideNumber))
                        .toList();
        for (String name : names) {
            if (!out.isEmpty()) out.append("\n\n");
            out.append(paragraphs(entries.get(name), "t"));
        }
        return out.toString();
    }

    private static Map<String, byte[]> unzip(byte[] content) throws IOException {
        Map<String, byte[]> entries = new HashMap<>();
        int expanded = 0;
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(content))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (entry.isDirectory()) continue;
                ByteArrayOutputStream data = new ByteArrayOutputStream();
                byte[] buffer = new byte[4096];
                int read;
                while ((read = zip.read(buffer)) != -1) {
                    expanded += read;
                    if (expanded > MAX_EXPANDED_BYTES)
                        throw new IOException("Office document expands beyond the supported size.");
                    data.write(buffer, 0, read);
                }
                String name = entry.getName().replace('\\', '/');
                if (name.startsWith("/") || name.contains("../"))
                    throw new IOException("Invalid Office archive entry.");
                entries.put(name, data.toByteArray());
            }
        }
        if (entries.isEmpty()) throw new IOException("Not an Office archive.");
        return entries;
    }

    private static XMLStreamReader reader(byte[] xml) throws XMLStreamException {
        XMLInputFactory factory = XMLInputFactory.newFactory();
        factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
        factory.setProperty("javax.xml.stream.isSupportingExternalEntities", false);
        return factory.createXMLStreamReader(
                new ByteArrayInputStream(xml), StandardCharsets.UTF_8.name());
    }

    private static int sheetNumber(String name) {
        return numberFrom(name, "sheet");
    }

    private static int slideNumber(String name) {
        return numberFrom(name, "slide");
    }

    private static int numberFrom(String name, String marker) {
        int start = name.lastIndexOf(marker) + marker.length();
        int end = name.indexOf('.', start);
        try {
            return Integer.parseInt(name.substring(start, end));
        } catch (RuntimeException ignored) {
            return Integer.MAX_VALUE;
        }
    }

    private static String extension(String filename) {
        if (filename == null) return "";
        int dot = filename.lastIndexOf('.');
        return dot < 0 ? "" : filename.substring(dot + 1).toLowerCase(Locale.ROOT);
    }
}
