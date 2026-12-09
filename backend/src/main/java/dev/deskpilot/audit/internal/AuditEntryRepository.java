package dev.deskpilot.audit.internal;

import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AuditEntryRepository extends JpaRepository<AuditEntry, UUID> {

    List<AuditEntry> findByTenantIdOrderByCreatedAtDesc(UUID tenantId, Pageable pageable);
}
