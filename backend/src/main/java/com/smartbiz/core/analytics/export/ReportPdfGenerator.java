package com.smartbiz.core.analytics.export;

import com.smartbiz.core.common.UnicodePdfRenderer;
import com.smartbiz.core.common.UnicodePdfRenderer.Align;
import com.smartbiz.core.common.UnicodePdfRenderer.Cell;
import com.smartbiz.core.common.UnicodePdfRenderer.Line;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Multi-page PDF 1.4 generator for SmartBiz analytical reports with embedded Unicode typography.
 */
@Component
public class ReportPdfGenerator {

    private static final int LINES_PER_PAGE = 48;
    private static final float LEFT_MARGIN = 32f;
    private static final float COLUMN_PADDING = 4f;

    public byte[] render(ReportTableModel model) {
        int columnCount = columnCount(model);
        List<Line> headerLines = buildHeaderLines(model);
        List<Line> tableHeaderLines = buildTableHeaderLines(model, columnCount);
        List<Line> rowLines = buildRowLines(model, columnCount);
        List<Line> footerLines = List.of(UnicodePdfRenderer.rule());
        List<List<Line>> pages = paginate(headerLines, tableHeaderLines, rowLines, footerLines);
        return UnicodePdfRenderer.render(pages, 8.5f, LEFT_MARGIN, 14f, 760f, true);
    }

    private List<Line> buildHeaderLines(ReportTableModel model) {
        List<Line> lines = new ArrayList<>();
        lines.add(UnicodePdfRenderer.rule());
        lines.add(UnicodePdfRenderer.text(model.title()));
        lines.add(UnicodePdfRenderer.text(model.subtitle()));
        lines.add(UnicodePdfRenderer.rule());

        if (!model.summaryLines().isEmpty()) {
            for (String summary : model.summaryLines()) {
                lines.add(UnicodePdfRenderer.text(truncate(summary, 84)));
            }
            lines.add(UnicodePdfRenderer.rule());
        }
        return lines;
    }

    private List<Line> buildTableHeaderLines(ReportTableModel model, int columnCount) {
        if (model.headers().isEmpty() || columnCount == 0) {
            return List.of();
        }
        List<Cell> cells = new ArrayList<>();
        for (int i = 0; i < model.headers().size(); i++) {
            cells.add(cell(model.headers().get(i), i, columnCount));
        }
        return List.of(
                new UnicodePdfRenderer.ColumnsLine(cells),
                UnicodePdfRenderer.rule()
        );
    }

    private List<Line> buildRowLines(ReportTableModel model, int columnCount) {
        List<Line> lines = new ArrayList<>();
        if (model.rows().isEmpty()) {
            lines.add(UnicodePdfRenderer.text("No records match the selected date range and filters."));
            return lines;
        }
        for (List<Object> row : model.rows()) {
            List<Cell> cells = new ArrayList<>();
            for (int i = 0; i < row.size(); i++) {
                Object value = row.get(i);
                cells.add(cell(value == null ? "-" : String.valueOf(value), i, columnCount));
            }
            lines.add(new UnicodePdfRenderer.ColumnsLine(cells));
        }
        return lines;
    }

    private Cell cell(String text, int index, int columnCount) {
        float usableWidth = UnicodePdfRenderer.PAGE_WIDTH - LEFT_MARGIN - UnicodePdfRenderer.RIGHT_MARGIN;
        float columnWidth = usableWidth / Math.max(1, columnCount);
        float x = LEFT_MARGIN + (index * columnWidth);
        return UnicodePdfRenderer.cell(text, x, Math.max(8f, columnWidth - COLUMN_PADDING), Align.LEFT);
    }

    private int columnCount(ReportTableModel model) {
        int count = model.headers().size();
        for (List<Object> row : model.rows()) {
            count = Math.max(count, row.size());
        }
        return count;
    }

    private List<List<Line>> paginate(
            List<Line> headerLines,
            List<Line> tableHeaderLines,
            List<Line> rowLines,
            List<Line> footerLines
    ) {
        List<List<Line>> pages = new ArrayList<>();
        List<Line> current = new ArrayList<>(headerLines);
        current.addAll(tableHeaderLines);
        for (Line rowLine : rowLines) {
            if (current.size() >= LINES_PER_PAGE) {
                pages.add(current);
                current = new ArrayList<>(tableHeaderLines);
            }
            current.add(rowLine);
        }
        for (Line footerLine : footerLines) {
            if (current.size() >= LINES_PER_PAGE) {
                pages.add(current);
                current = new ArrayList<>(tableHeaderLines);
            }
            current.add(footerLine);
        }
        pages.add(current);
        return pages;
    }

    private String truncate(String text, int maxLen) {
        if (text == null) {
            return "";
        }
        return text.length() <= maxLen ? text : text.substring(0, maxLen - 3) + "...";
    }
}
