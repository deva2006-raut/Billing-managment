package com.smartbiz.core.analytics.dto;

import java.time.LocalDate;

public record DateRangeMetadata(
        String preset,
        String timezone,
        LocalDate fromDate,
        LocalDate toDate,
        LocalDate previousFromDate,
        LocalDate previousToDate
) {
}
