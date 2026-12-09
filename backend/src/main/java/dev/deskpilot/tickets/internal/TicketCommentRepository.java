package dev.deskpilot.tickets.internal;

import java.util.List;
import java.util.UUID;

import dev.deskpilot.tickets.AuthorType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;

public interface TicketCommentRepository extends JpaRepository<TicketComment, UUID> {

    List<TicketComment> findByTicketIdAndTenantIdOrderByCreatedAtAsc(UUID ticketId, UUID tenantId);

    @Modifying
    void deleteByTicketIdAndTenantIdAndAuthorType(UUID ticketId, UUID tenantId, AuthorType authorType);
}
