package dev.deskpilot.analytics;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import dev.deskpilot.tickets.TicketAnalyticsRow;
import dev.deskpilot.tickets.TicketPriority;
import dev.deskpilot.tickets.TicketService;
import dev.deskpilot.tickets.TicketStatus;
import dev.deskpilot.tickets.TriageStatus;
import org.springframework.stereotype.Service;

@Service
public class AnalyticsService {

    private final TicketService ticketService;

    public AnalyticsService(TicketService ticketService) {
        this.ticketService = ticketService;
    }

    public Summary summary(UUID tenantId, int requestedDays) {
        int days = Math.max(7, Math.min(requestedDays, 90));
        Instant since = Instant.now().minus(Duration.ofDays(days));
        List<TicketAnalyticsRow> all = ticketService.analyticsRows(tenantId);
        List<TicketAnalyticsRow> window = all.stream().filter(row -> row.createdAt().isAfter(since)).toList();
        List<TicketAnalyticsRow> active = all.stream()
                .filter(row -> row.status() == TicketStatus.OPEN || row.status() == TicketStatus.PENDING)
                .toList();

        long open = active.size();
        long unassigned = active.stream().filter(row -> row.assigneeId() == null).count();
        long breached = active.stream()
                .filter(row -> row.firstResponseBreached() || row.resolutionBreached()).count();

        double avgFirstResponse = all.stream()
                .filter(row -> row.firstRespondedAt() != null)
                .mapToLong(row -> Duration.between(row.createdAt(), row.firstRespondedAt()).toMinutes())
                .average().orElse(0);
        double avgResolution = all.stream()
                .filter(row -> row.resolvedAt() != null)
                .mapToLong(row -> Duration.between(row.createdAt(), row.resolvedAt()).toMinutes())
                .average().orElse(0);

        List<TicketAnalyticsRow> resolved = all.stream()
                .filter(row -> row.status() == TicketStatus.RESOLVED || row.status() == TicketStatus.CLOSED)
                .toList();
        double compliance = resolved.isEmpty() ? 100.0 : resolved.stream()
                .filter(row -> !row.firstResponseBreached() && !row.resolutionBreached()).count()
                * 100.0 / resolved.size();

        long aiTriaged = all.stream().filter(row -> row.triageStatus() == TriageStatus.TRIAGED).count();
        long needsReview = all.stream().filter(row -> row.triageStatus() == TriageStatus.NEEDS_REVIEW).count();
        double aiConfidence = all.stream().filter(row -> row.aiConfidence() != null)
                .mapToDouble(TicketAnalyticsRow::aiConfidence).average().orElse(0);

        Map<LocalDate, Long> dayCounts = new LinkedHashMap<>();
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        for (int offset = days - 1; offset >= 0; offset--) {
            dayCounts.put(today.minusDays(offset), 0L);
        }
        for (TicketAnalyticsRow row : window) {
            LocalDate day = row.createdAt().atZone(ZoneOffset.UTC).toLocalDate();
            if (dayCounts.containsKey(day)) {
                dayCounts.merge(day, 1L, Long::sum);
            }
        }
        List<DayCount> volumeByDay = dayCounts.entrySet().stream()
                .map(entry -> new DayCount(entry.getKey().toString(), entry.getValue()))
                .toList();

        Map<String, Long> categoryCounts = new LinkedHashMap<>();
        window.forEach(row -> categoryCounts.merge(row.category() == null ? "uncategorized" : row.category(),
                1L, Long::sum));
        List<CategoryCount> byCategory = categoryCounts.entrySet().stream()
                .sorted((a, b) -> Long.compare(b.getValue(), a.getValue()))
                .map(entry -> new CategoryCount(entry.getKey(), entry.getValue()))
                .toList();

        Map<TicketStatus, Long> statusCounts = new EnumMap<>(TicketStatus.class);
        for (TicketStatus status : TicketStatus.values()) {
            statusCounts.put(status, all.stream().filter(row -> row.status() == status).count());
        }
        List<StatusCount> byStatus = statusCounts.entrySet().stream()
                .map(entry -> new StatusCount(entry.getKey().name(), entry.getValue()))
                .toList();

        Map<TicketPriority, Long> priorityCounts = new EnumMap<>(TicketPriority.class);
        for (TicketPriority priority : TicketPriority.values()) {
            priorityCounts.put(priority, all.stream().filter(row -> row.priority() == priority).count());
        }
        List<PriorityCount> byPriority = priorityCounts.entrySet().stream()
                .map(entry -> new PriorityCount(entry.getKey().name(), entry.getValue()))
                .toList();

        return new Summary(open, unassigned, breached, all.size(), Math.round(avgFirstResponse),
                Math.round(avgResolution), Math.round(compliance * 10.0) / 10.0, aiTriaged, needsReview,
                Math.round(aiConfidence * 1000.0) / 1000.0, volumeByDay, byCategory, byStatus, byPriority);
    }

    public record Summary(long activeTickets, long unassignedTickets, long breachedTickets,
                          long totalTickets, long avgFirstResponseMinutes, long avgResolutionMinutes,
                          double slaCompliancePct, long aiTriaged, long needsReview, double aiAvgConfidence,
                          List<DayCount> volumeByDay, List<CategoryCount> volumeByCategory,
                          List<StatusCount> statusBreakdown, List<PriorityCount> priorityBreakdown) {
    }

    public record DayCount(String date, long count) {
    }

    public record CategoryCount(String category, long count) {
    }

    public record StatusCount(String status, long count) {
    }

    public record PriorityCount(String priority, long count) {
    }
}
