package com.smartbiz.core.analytics.export;

import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Dependency-free multi-page PDF 1.4 generator for SmartBiz analytical reports.
 */
@Component
public class ReportPdfGenerator {

    private static final int LINES_PER_PAGE = 48;

    public byte[] render(ReportTableModel model) {
        List<String> allLines = buildLines(model);
        List<List<String>> pages = new ArrayList<>();
        for (int i = 0; i < allLines.size(); i += LINES_PER_PAGE) {
            pages.add(allLines.subList(i, Math.min(i + LINES_PER_PAGE, allLines.size())));
        }
        if (pages.isEmpty()) {
            pages.add(List.of(model.title(), "No rows found."));
        }
        return assembleMultiPagePdf(pages);
    }

    private List<String> buildLines(ReportTableModel model) {
        List<String> lines = new ArrayList<>();
        lines.add("==================================================================================");
        lines.add(model.title());
        lines.add(model.subtitle());
        lines.add("==================================================================================");

        if (!model.summaryLines().isEmpty()) {
            for (String summary : model.summaryLines()) {
                lines.add(truncate(summary, 84));
            }
            lines.add("----------------------------------------------------------------------------------");
        }

        if (!model.headers().isEmpty()) {
            lines.add(formatRow(model.headers()));
            lines.add("----------------------------------------------------------------------------------");
        }

        if (model.rows().isEmpty()) {
            lines.add("No records match the selected date range and filters.");
        } else {
            for (List<Object> row : model.rows()) {
                List<String> stringRow = row.stream()
                        .map(val -> val == null ? "-" : String.valueOf(val))
                        .toList();
                lines.add(formatRow(stringRow));
            }
        }
        lines.add("==================================================================================");
        return lines;
    }

    private String formatRow(List<String> cols) {
        StringBuilder sb = new StringBuilder();
        int width = Math.max(8, 82 / Math.max(1, cols.size()));
        for (int i = 0; i < cols.size(); i++) {
            String cell = truncate(cols.get(i), Math.max(6, width - 1));
            sb.append(String.format("%-" + width + "s", cell));
        }
        return truncate(sb.toString(), 86);
    }

    private byte[] assembleMultiPagePdf(List<List<String>> pages) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        List<Integer> offsets = new ArrayList<>();
        writeAscii(out, "%PDF-1.4\n");

        int pageCount = pages.size();
        int fontObjId = 3;
        int firstPageObjId = 4;

        // Object 1: Catalog
        offsets.add(out.size());
        writeAscii(out, "1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n");

        // Object 2: Pages
        StringBuilder kids = new StringBuilder("[");
        for (int p = 0; p < pageCount; p++) {
            int pageObjId = firstPageObjId + (p * 2);
            kids.append(pageObjId).append(" 0 R ");
        }
        kids.append("]");
        offsets.add(out.size());
        writeAscii(out, "2 0 obj\n<< /Type /Pages /Kids " + kids + " /Count " + pageCount + " >>\nendobj\n");

        // Object 3: Courier Font
        offsets.add(out.size());
        writeAscii(out, fontObjId + " 0 obj\n<< /Type /Font /Subtype /Type1 /BaseFont /Courier >>\nendobj\n");

        // Page + Content stream pairs
        for (int p = 0; p < pageCount; p++) {
            int pageObjId = firstPageObjId + (p * 2);
            int contentObjId = pageObjId + 1;

            offsets.add(out.size());
            writeAscii(out, pageObjId + " 0 obj\n<< /Type /Page /Parent 2 0 R /MediaBox [0 0 612 792] "
                    + "/Resources << /Font << /F1 " + fontObjId + " 0 R >> >> "
                    + "/Contents " + contentObjId + " 0 R >>\nendobj\n");

            byte[] streamBytes = buildPageStream(pages.get(p), p + 1, pageCount);
            offsets.add(out.size());
            writeAscii(out, contentObjId + " 0 obj\n<< /Length " + streamBytes.length + " >>\nstream\n");
            out.writeBytes(streamBytes);
            writeAscii(out, "\nendstream\nendobj\n");
        }

        int totalObjects = offsets.size() + 1;
        int xrefStart = out.size();
        writeAscii(out, "xref\n0 " + totalObjects + "\n");
        writeAscii(out, "0000000000 65535 f \n");
        for (int offset : offsets) {
            writeAscii(out, String.format("%010d 00000 n \n", offset));
        }

        writeAscii(out, "trailer\n<< /Size " + totalObjects + " /Root 1 0 R >>\nstartxref\n" + xrefStart + "\n%%EOF\n");
        return out.toByteArray();
    }

    private byte[] buildPageStream(List<String> lines, int pageNum, int totalPages) {
        StringBuilder sb = new StringBuilder();
        sb.append("BT\n/F1 8.5 Tf\n");
        int y = 760;
        for (String line : lines) {
            sb.append("1 0 0 1 32 ").append(y).append(" Tm\n");
            sb.append("(").append(escapePdfText(line)).append(") Tj\n");
            y -= 14;
        }
        sb.append("1 0 0 1 32 28 Tm\n");
        sb.append("(Page ").append(pageNum).append(" of ").append(totalPages).append(") Tj\n");
        sb.append("ET\n");
        return sb.toString().getBytes(StandardCharsets.ISO_8859_1);
    }

    private void writeAscii(ByteArrayOutputStream out, String text) {
        out.writeBytes(text.getBytes(StandardCharsets.ISO_8859_1));
    }

    private String escapePdfText(String text) {
        return text.replace("\r", " ")
                .replace("\n", " ")
                .replace("\\", "\\\\")
                .replace("(", "\\(")
                .replace(")", "\\)");
    }

    private String truncate(String text, int maxLen) {
        if (text == null) {
            return "";
        }
        return text.length() <= maxLen ? text : text.substring(0, maxLen - 3) + "...";
    }
}
