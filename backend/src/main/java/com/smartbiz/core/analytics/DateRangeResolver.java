package com.smartbiz.core.analytics;

import com.smartbiz.core.common.BadRequestException;
import org.springframework.stereotype.Component;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;

@Component
public class DateRangeResolver {

    public enum DateRangePreset {
        TODAY,
        THIS_WEEK,
        THIS_MONTH,
        THIS_YEAR,
        CUSTOM
    }

    public record ResolvedDateRange(
            DateRangePreset preset,
            ZoneId zoneId,
            LocalDate fromDate,
            LocalDate toDate,
            Instant fromInstant,
            Instant toInstant,
            LocalDate prevFromDate,
            LocalDate prevToDate,
            Instant prevFromInstant,
            Instant prevToInstant
    ) {
    }

    public ResolvedDateRange resolve(
            DateRangePreset preset,
            String fromRaw,
            String toRaw,
            String timezoneRaw
    ) {
        ZoneId zoneId = resolveZone(timezoneRaw);
        LocalDate today = LocalDate.now(zoneId);
        DateRangePreset effectivePreset = resolvePreset(preset, fromRaw, toRaw);

        LocalDate fromDate;
        LocalDate toDate;

        switch (effectivePreset) {
            case TODAY -> {
                fromDate = today;
                toDate = today;
            }
            case THIS_WEEK -> {
                fromDate = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
                toDate = today;
            }
            case THIS_MONTH -> {
                fromDate = today.withDayOfMonth(1);
                toDate = today;
            }
            case THIS_YEAR -> {
                fromDate = today.withDayOfYear(1);
                toDate = today;
            }
            case CUSTOM -> {
                fromDate = parseDate(fromRaw, "from");
                toDate = parseDate(toRaw, "to");
                if (fromDate == null || toDate == null) {
                    throw new BadRequestException("Both 'from' and 'to' dates are required for CUSTOM range.");
                }
            }
            default -> throw new BadRequestException("Unsupported date range preset.");
        }

        if (fromDate.isAfter(toDate)) {
            throw new BadRequestException("'from' date cannot be after 'to' date.");
        }
        long spanDays = ChronoUnit.DAYS.between(fromDate, toDate) + 1;
        if (spanDays > 3660) {
            throw new BadRequestException("Date range cannot exceed 10 years (3660 days).");
        }

        LocalDate prevToDate = fromDate.minusDays(1);
        LocalDate prevFromDate = prevToDate.minusDays(spanDays - 1);

        return new ResolvedDateRange(
                effectivePreset,
                zoneId,
                fromDate,
                toDate,
                startOfDayInstant(fromDate, zoneId),
                endOfDayInstant(toDate, zoneId),
                prevFromDate,
                prevToDate,
                startOfDayInstant(prevFromDate, zoneId),
                endOfDayInstant(prevToDate, zoneId)
        );
    }

    private DateRangePreset resolvePreset(DateRangePreset preset, String fromRaw, String toRaw) {
        boolean hasCustomDates = (fromRaw != null && !fromRaw.isBlank()) || (toRaw != null && !toRaw.isBlank());
        if (preset == null) {
            return hasCustomDates ? DateRangePreset.CUSTOM : DateRangePreset.THIS_MONTH;
        }
        return preset;
    }

    public ZoneId resolveZone(String timezoneRaw) {
        if (timezoneRaw == null || timezoneRaw.isBlank()) {
            return ZoneId.of("UTC");
        }
        try {
            return ZoneId.of(timezoneRaw.trim());
        } catch (Exception ex) {
            throw new BadRequestException("Invalid timezone identifier: " + timezoneRaw);
        }
    }

    private LocalDate parseDate(String raw, String paramName) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(raw.trim());
        } catch (Exception ex) {
            throw new BadRequestException("Invalid '" + paramName + "' date (expected YYYY-MM-DD): " + raw);
        }
    }

    private Instant startOfDayInstant(LocalDate date, ZoneId zoneId) {
        return date.atStartOfDay(zoneId).toInstant();
    }

    private Instant endOfDayInstant(LocalDate date, ZoneId zoneId) {
        return date.plusDays(1).atStartOfDay(zoneId).toInstant().minus(1, ChronoUnit.MICROS);
    }
}
