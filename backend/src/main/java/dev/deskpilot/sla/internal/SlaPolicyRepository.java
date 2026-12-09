package dev.deskpilot.sla.internal;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import dev.deskpilot.tickets.TicketPriority;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SlaPolicyRepository extends JpaRepository<SlaPolicy, UUID> {

    Optional<SlaPolicy> findByTenantIdAndPriority(UUID tenantId, TicketPriority priority);

    List<SlaPolicy> findByTenantIdOrderByPriorityAsc(UUID tenantId);
}
