package com.smartbiz.core.analytics.export;

import java.util.List;

public record ReportTableModel(
        String sheetName,
        String title,
        String subtitle,
        List<String> headers,
        List<List<Object>> rows,
        List<String> summaryLines
) {
}
