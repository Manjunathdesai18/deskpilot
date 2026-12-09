package dev.deskpilot.tickets.internal;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import dev.deskpilot.tickets.TicketStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TicketRepository extends JpaRepository<Ticket, Long>, JpaSpecificationExecutor<Ticket> {

    @Query("select t from Ticket t where t.id = :id")
    Optional<Ticket> findByPublicId(@Param("id") UUID id);

    Optional<Ticket> findByIdAndTenantId(UUID id, UUID tenantId);

    Optional<Ticket> findByTenantIdAndMessageId(UUID tenantId, String messageId);

    List<Ticket> findByTenantId(UUID tenantId);

    @Query("""
            select t from Ticket t
            where t.status in :statuses
              and (t.firstResponseDueAt is not null or t.resolutionDueAt is not null)
            """)
    List<Ticket> findActiveForSla(@Param("statuses") Collection<TicketStatus> statuses);

    @Query("""
            select t from Ticket t
            where t.firstResponseDueAt <= :now
              and t.firstRespondedAt is null
              and t.firstResponseBreached = false
              and t.status in :statuses
            order by t.firstResponseDueAt asc
            """)
    List<Ticket> findDueFirstResponses(@Param("now") Instant now,
                                       @Param("statuses") Collection<TicketStatus> statuses,
                                       Pageable pageable);

    @Query("""
            select t from Ticket t
            where t.resolutionDueAt <= :now
              and t.resolvedAt is null
              and t.resolutionBreached = false
              and t.status in :statuses
            order by t.resolutionDueAt asc
            """)
    List<Ticket> findDueResolutions(@Param("now") Instant now,
                                    @Param("statuses") Collection<TicketStatus> statuses,
                                    Pageable pageable);
}
