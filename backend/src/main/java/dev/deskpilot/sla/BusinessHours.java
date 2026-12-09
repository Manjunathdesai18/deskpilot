package dev.deskpilot.sla;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;

import dev.deskpilot.sla.internal.SlaPolicy;

/**
 * Adds business minutes to an instant, skipping weekends and non-working hours. Public
 * holidays are a tenant setting we can layer on later; keeping the calculator pure makes it
 * straightforward to unit test.
 */
public final class BusinessHours {

    private BusinessHours() {
    }

    public static Instant addBusinessMinutes(Instant start, long minutes, SlaPolicy policy) {
        if (minutes <= 0) {
            return start;
        }
        ZoneId zone = ZoneId.of(policy.getTimezone());
        Set<DayOfWeek> workdays = parseWorkdays(policy.getWorkdays());
        LocalTime startTime = LocalTime.of(Math.max(0, Math.min(policy.getWorkdayStart(), 23)), 0);
        LocalTime endTime = LocalTime.of(Math.max(0, Math.min(policy.getWorkdayEnd(), 24) - 1), 59);
        ZonedDateTime cursor = start.atZone(zone);
        long remaining = minutes;
        int guard = 0;
        while (remaining > 0 && guard++ < 10_000) {
            if (!workdays.contains(cursor.getDayOfWeek())) {
                cursor = nextDay(cursor, startTime);
                continue;
            }
            if (cursor.toLocalTime().isBefore(startTime)) {
                cursor = cursor.with(startTime);
            }
            if (cursor.toLocalTime().isAfter(endTime) || cursor.toLocalTime().equals(endTime)) {
                cursor = nextDay(cursor, startTime);
                continue;
            }
            ZonedDateTime endOfDay = cursor.with(endTime);
            long available = Math.max(0, Duration.between(cursor, endOfDay).toMinutes());
            if (available <= 0) {
                cursor = nextDay(cursor, startTime);
                continue;
            }
            if (remaining <= available) {
                return cursor.plusMinutes(remaining).toInstant();
            }
            remaining -= available;
            cursor = nextDay(cursor, startTime);
        }
        return cursor.toInstant();
    }

    private static ZonedDateTime nextDay(ZonedDateTime cursor, LocalTime startTime) {
        return cursor.plusDays(1).with(startTime);
    }

    private static Set<DayOfWeek> parseWorkdays(String raw) {
        Set<DayOfWeek> days = EnumSet.noneOf(DayOfWeek.class);
        if (raw == null || raw.isBlank()) {
            days.addAll(EnumSet.of(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY,
                    DayOfWeek.THURSDAY, DayOfWeek.FRIDAY));
            return days;
        }
        for (String token : raw.split(",")) {
            String key = token.trim().toUpperCase(Locale.ROOT);
            switch (key) {
                case "MON", "MONDAY" -> days.add(DayOfWeek.MONDAY);
                case "TUE", "TUESDAY" -> days.add(DayOfWeek.TUESDAY);
                case "WED", "WEDNESDAY" -> days.add(DayOfWeek.WEDNESDAY);
                case "THU", "THURSDAY" -> days.add(DayOfWeek.THURSDAY);
                case "FRI", "FRIDAY" -> days.add(DayOfWeek.FRIDAY);
                case "SAT", "SATURDAY" -> days.add(DayOfWeek.SATURDAY);
                case "SUN", "SUNDAY" -> days.add(DayOfWeek.SUNDAY);
                default -> {
                }
            }
        }
        return days.isEmpty()
                ? EnumSet.of(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY,
                        DayOfWeek.THURSDAY, DayOfWeek.FRIDAY)
                : days;
    }
}
