package dev.deskpilot.identity;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import dev.deskpilot.audit.AuditService;
import dev.deskpilot.identity.internal.ApiKeyEntity;
import dev.deskpilot.identity.internal.ApiKeyRepository;
import dev.deskpilot.shared.error.ApiException;
import dev.deskpilot.shared.security.AuthUser;
import dev.deskpilot.shared.security.SecurityBeansConfig;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ApiKeyService {

    private static final Set<String> ALLOWED_SCOPES = Set.of(
            "tickets:read", "tickets:write", "knowledge:read", "analytics:read", "admin");

    private final ApiKeyRepository repository;
    private final AuditService auditService;

    public ApiKeyService(ApiKeyRepository repository, AuditService auditService) {
        this.repository = repository;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<ApiKeyView> list(UUID tenantId) {
        return repository.findByTenantIdOrderByCreatedAtDesc(tenantId).stream()
                .map(key -> new ApiKeyView(key.getId(), key.getName(), key.getPrefix(),
                        scopes(key.getScopes()), key.getCreatedAt(), key.getLastUsedAt(),
                        key.getRevokedAt() != null))
                .toList();
    }

    @Transactional
    public CreatedApiKey create(AuthUser actor, CreateApiKeyRequest request) {
        List<String> requested = request.scopes().stream()
                .map(scope -> scope.toLowerCase(Locale.ROOT).trim())
                .distinct()
                .toList();
        List<String> invalid = requested.stream().filter(scope -> !ALLOWED_SCOPES.contains(scope)).toList();
        if (!invalid.isEmpty()) {
            throw ApiException.badRequest("Unknown scopes: " + String.join(", ", invalid));
        }
        if (requested.isEmpty()) {
            throw ApiException.badRequest("At least one scope is required.");
        }
        String raw = "dp_live_" + SecurityBeansConfig.randomToken(32);
        ApiKeyEntity entity = new ApiKeyEntity();
        entity.setId(UUID.randomUUID());
        entity.setTenantId(actor.tenantId());
        entity.setName(request.name().trim());
        entity.setPrefix(raw.substring(0, 16));
        entity.setKeyHash(SecurityBeansConfig.sha256(raw));
        entity.setScopes(String.join(",", requested));
        entity.setCreatedBy(actor.userId());
        entity.setCreatedAt(Instant.now());
        repository.save(entity);
        auditService.record(actor.tenantId(), actor, "api_key.created", "api_key", entity.getId().toString(),
                Map.of("name", entity.getName(), "scopes", String.join(",", requested)));
        return new CreatedApiKey(entity.getId(), entity.getName(), entity.getPrefix(), raw,
                requested, entity.getCreatedAt());
    }

    @Transactional
    public void revoke(AuthUser actor, UUID id) {
        ApiKeyEntity entity = repository.findByIdAndTenantId(id, actor.tenantId())
                .orElseThrow(() -> ApiException.notFound("API key not found"));
        if (entity.getRevokedAt() == null) {
            entity.setRevokedAt(Instant.now());
            repository.save(entity);
            auditService.record(actor.tenantId(), actor, "api_key.revoked", "api_key", id.toString(),
                    Map.of("name", entity.getName()));
        }
    }

    /**
     * Called by the authentication filter. The raw key is never stored; only its SHA-256 hash.
     */
    @Transactional
    public Optional<AuthUser> authenticate(String rawKey) {
        return repository.findByKeyHashAndRevokedAtIsNull(SecurityBeansConfig.sha256(rawKey))
                .map(key -> {
                    key.setLastUsedAt(Instant.now());
                    repository.save(key);
                    String role = roleFor(scopes(key.getScopes()));
                    return new AuthUser(null, key.getTenantId(), "api-key:" + key.getPrefix(),
                            "API key · " + key.getName(), role);
                });
    }

    public static List<String> scopes(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        return Arrays.stream(raw.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();
    }

    private String roleFor(List<String> scopes) {
        if (scopes.contains("admin")) {
            return "ADMIN";
        }
        if (scopes.contains("tickets:write")) {
            return "AGENT";
        }
        return "VIEWER";
    }

    public record CreateApiKeyRequest(
            @jakarta.validation.constraints.NotBlank
            @jakarta.validation.constraints.Size(max = 80) String name,
            @jakarta.validation.constraints.NotEmpty List<String> scopes) {
    }

    public record ApiKeyView(UUID id, String name, String prefix, List<String> scopes,
                             Instant createdAt, Instant lastUsedAt, boolean revoked) {
    }

    public record CreatedApiKey(UUID id, String name, String prefix, String key,
                                List<String> scopes, Instant createdAt) {
    }
}
