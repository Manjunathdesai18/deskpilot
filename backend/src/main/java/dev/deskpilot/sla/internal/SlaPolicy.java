package dev.deskpilot.sla.internal;

import java.time.Instant;
import java.util.UUID;

import dev.deskpilot.tickets.TicketPriority;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "sla_policies")
@Getter
@Setter
@NoArgsConstructor
public class SlaPolicy {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(nullable = false)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TicketPriority priority;

    @Column(name = "first_response_minutes", nullable = false)
    private int firstResponseMinutes;

    @Column(name = "resolution_minutes", nullable = false)
    private int resolutionMinutes;

    @Column(nullable = false)
    private String timezone;

    @Column(name = "workday_start", nullable = false)
    private int workdayStart;

    @Column(name = "workday_end", nullable = false)
    private int workdayEnd;

    @Column(nullable = false)
    private String workdays;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
}
