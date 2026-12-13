package com.smartbiz.core.common;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;

public final class DateFilterUtils {

    private DateFilterUtils() {
    }

    public static Instant parseDateBound(String raw, boolean startOfDay) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String trimmed = raw.trim();
        try {
            if (trimmed.length() == 10) {
                LocalDate date = LocalDate.parse(trimmed);
                return startOfDay
                        ? date.atStartOfDay().toInstant(ZoneOffset.UTC)
                        : date.plusDays(1).atStartOfDay().minusNanos(1).toInstant(ZoneOffset.UTC);
            }
            return Instant.parse(trimmed);
        } catch (Exception ex) {
            throw new BadRequestException("Invalid date filter: " + raw);
        }
    }
}
