package com.smartbiz.core.analytics.export;

import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Dependency-free OOXML (.xlsx) workbook generator backed by standard ZipOutputStream.
 */
@Component
public class ExcelReportExporter {

    public byte[] export(ReportTableModel model) {
        String safeSheetName = sanitizeSheetName(model.sheetName());
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream();
             ZipOutputStream zip = new ZipOutputStream(baos, StandardCharsets.UTF_8)) {

            writeEntry(zip, "[Content_Types].xml", contentTypesXml());
            writeEntry(zip, "_rels/.rels", rootRelsXml());
            writeEntry(zip, "xl/workbook.xml", workbookXml(safeSheetName));
            writeEntry(zip, "xl/_rels/workbook.xml.rels", workbookRelsXml());
            writeEntry(zip, "xl/styles.xml", stylesXml());
            writeEntry(zip, "xl/worksheets/sheet1.xml", worksheetXml(model));

            zip.finish();
            return baos.toByteArray();
        } catch (IOException ex) {
            throw new UncheckedIOException("Failed to generate XLSX export.", ex);
        }
    }

    private void writeEntry(ZipOutputStream zip, String name, String xml) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(xml.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    private String worksheetXml(ReportTableModel model) {
        StringBuilder sb = new StringBuilder();
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>");
        sb.append("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">");
        sb.append("<sheetData>");

        int rowNum = 1;
        // Title & Subtitle rows
        sb.append(buildRow(rowNum++, List.of(model.title()), 1));
        sb.append(buildRow(rowNum++, List.of(model.subtitle()), 0));

        for (String summary : model.summaryLines()) {
            sb.append(buildRow(rowNum++, List.of(summary), 0));
        }

        // Blank separator
        rowNum++;

        // Headers
        if (!model.headers().isEmpty()) {
            sb.append(buildRow(rowNum++, List.copyOf(model.headers()), 1));
        }

        // Data rows
        for (List<Object> dataRow : model.rows()) {
            sb.append(buildRow(rowNum++, dataRow, 0));
        }

        sb.append("</sheetData></worksheet>");
        return sb.toString();
    }

    private String buildRow(int rowNum, List<Object> values, int styleIndex) {
        StringBuilder sb = new StringBuilder();
        sb.append("<row r=\"").append(rowNum).append("\">");
        for (int col = 0; col < values.size(); col++) {
            String cellRef = columnName(col) + rowNum;
            Object val = values.get(col);
            if (val instanceof Number num) {
                sb.append("<c r=\"").append(cellRef).append("\" s=\"").append(styleIndex)
                        .append("\" t=\"n\"><v>").append(num).append("</v></c>");
            } else {
                String text = sanitizeSpreadsheetText(val == null ? "" : String.valueOf(val));
                sb.append("<c r=\"").append(cellRef).append("\" s=\"").append(styleIndex)
                        .append("\" t=\"inlineStr\"><is><t xml:space=\"preserve\">")
                        .append(escapeXml(text))
                        .append("</t></is></c>");
            }
        }
        sb.append("</row>");
        return sb.toString();
    }

    private String sanitizeSpreadsheetText(String text) {
        if (text.isEmpty()) {
            return text;
        }
        char first = text.charAt(0);
        boolean dangerous = first == '=' || first == '+' || first == '@' || first == '\t' || first == '\r'
                || (first == '-' && !text.matches("^-\\$?[0-9][0-9,]*(\\.[0-9]+)?%?$"));
        return dangerous ? "'" + text : text;
    }

    private String columnName(int zeroBasedCol) {
        StringBuilder sb = new StringBuilder();
        int n = zeroBasedCol;
        while (n >= 0) {
            sb.insert(0, (char) ('A' + (n % 26)));
            n = (n / 26) - 1;
        }
        return sb.toString();
    }

    private String sanitizeSheetName(String raw) {
        String base = (raw == null || raw.isBlank()) ? "Report" : raw.replaceAll("[\\\\/?*\\[\\]:]", "_").trim();
        return base.length() > 31 ? base.substring(0, 31) : base;
    }

    private String escapeXml(String raw) {
        StringBuilder sb = new StringBuilder(raw.length());
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c < 0x20 && c != '\t' && c != '\n' && c != '\r') {
                continue;
            }
            switch (c) {
                case '&' -> sb.append("&amp;");
                case '<' -> sb.append("&lt;");
                case '>' -> sb.append("&gt;");
                case '"' -> sb.append("&quot;");
                case '\'' -> sb.append("&apos;");
                default -> sb.append(c);
            }
        }
        return sb.toString();
    }

    private String contentTypesXml() {
        return """
                <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
                  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
                  <Default Extension="xml" ContentType="application/xml"/>
                  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
                  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
                  <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
                </Types>
                """.strip();
    }

    private String rootRelsXml() {
        return """
                <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
                </Relationships>
                """.strip();
    }

    private String workbookXml(String sheetName) {
        return """
                <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <workbook xmlns="http://schemas.openxmlformats.org/package/2006/workbook"
                          xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
                  <sheets>
                    <sheet name="%s" sheetId="1" r:id="rId1"/>
                  </sheets>
                </workbook>
                """.formatted(escapeXml(sheetName)).strip();
    }

    private String workbookRelsXml() {
        return """
                <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
                  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
                </Relationships>
                """.strip();
    }

    private String stylesXml() {
        return """
                <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <styleSheet xmlns="http://schemas.openxmlformats.org/package/2006/spreadsheetml/2006/main">
                  <fonts count="2">
                    <font><sz val="11"/><name val="Calibri"/></font>
                    <font><b/><sz val="11"/><name val="Calibri"/></font>
                  </fonts>
                  <fills count="2">
                    <fill><patternFill patternType="none"/></fill>
                    <fill><patternFill patternType="gray125"/></fill>
                  </fills>
                  <borders count="1">
                    <border><left/><right/><top/><bottom/><diagonal/></border>
                  </borders>
                  <cellStyleXfs count="1">
                    <xf numFmtId="0" fontId="0" fillId="0" borderId="0"/>
                  </cellStyleXfs>
                  <cellXfs count="2">
                    <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
                    <xf numFmtId="0" fontId="1" fillId="0" borderId="0" xfId="0" applyFont="1"/>
                  </cellXfs>
                </styleSheet>
                """.strip();
    }
}
