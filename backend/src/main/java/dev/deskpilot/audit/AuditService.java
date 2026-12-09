package dev.deskpilot.audit;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.deskpilot.audit.internal.AuditEntry;
import dev.deskpilot.audit.internal.AuditEntryRepository;
import dev.deskpilot.shared.security.AuthUser;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuditService {

    private final AuditEntryRepository repository;
    private final ObjectMapper objectMapper;

    public AuditService(AuditEntryRepository repository, ObjectMapper objectMapper) {
        this.repository = repository;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public void record(UUID tenantId, AuthUser actor, String action, String entityType,
                       String entityId, Map<String, Object> diff) {
        AuditEntry entry = new AuditEntry();
        entry.setId(UUID.randomUUID());
        entry.setTenantId(tenantId);
        entry.setActorId(actor == null ? null : actor.userId());
        entry.setActorEmail(actor == null ? "system@deskpilot" : actor.email());
        entry.setAction(action);
        entry.setEntityType(entityType);
        entry.setEntityId(entityId);
        entry.setCreatedAt(Instant.now());
        try {
            entry.setDiffJson(objectMapper.writeValueAsString(diff == null ? Map.of() : diff));
        } catch (JsonProcessingException ex) {
            entry.setDiffJson("{}");
        }
        repository.save(entry);
    }

    @Transactional(readOnly = true)
    public List<AuditView> list(UUID tenantId, int limit) {
        int capped = Math.max(1, Math.min(limit, 200));
        return repository.findByTenantIdOrderByCreatedAtDesc(tenantId, PageRequest.of(0, capped))
                .stream()
                .map(entry -> new AuditView(entry.getId(), entry.getActorEmail(), entry.getAction(),
                        entry.getEntityType(), entry.getEntityId(), entry.getDiffJson(), entry.getCreatedAt()))
                .toList();
    }

    public record AuditView(UUID id, String actor, String action, String entityType, String entityId,
                            String diff, Instant createdAt) {
    }
}
