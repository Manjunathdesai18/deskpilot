package dev.deskpilot.identity;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Optional;
import java.util.UUID;

import dev.deskpilot.identity.internal.Tenant;
import dev.deskpilot.identity.internal.TenantRepository;
import dev.deskpilot.shared.error.ApiException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Narrow tenant lookup exposed to the tickets module for inbound webhooks. It never leaks
 * the inbound secret, only verifies it.
 */
@Service
public class TenantDirectory {

    private final TenantRepository tenantRepository;

    public TenantDirectory(TenantRepository tenantRepository) {
        this.tenantRepository = tenantRepository;
    }

    @Transactional(readOnly = true)
    public Optional<AuthDtos.TenantInfo> findBySlug(String slug) {
        return tenantRepository.findBySlug(slug).map(this::toInfo);
    }

    @Transactional(readOnly = true)
    public Optional<UUID> authenticateInbound(String slug, String secret) {
        if (slug == null || slug.isBlank() || secret == null || secret.isBlank()) {
            return Optional.empty();
        }
        return tenantRepository.findBySlug(slug)
                .filter(tenant -> tenant.getInboundSecret() != null)
                .filter(tenant -> MessageDigest.isEqual(
                        tenant.getInboundSecret().getBytes(StandardCharsets.UTF_8),
                        secret.getBytes(StandardCharsets.UTF_8)))
                .map(Tenant::getId);
    }

    @Transactional(readOnly = true)
    public AuthDtos.TenantInfo require(UUID tenantId) {
        return tenantRepository.findById(tenantId)
                .map(this::toInfo)
                .orElseThrow(() -> ApiException.notFound("Workspace not found"));
    }

    private AuthDtos.TenantInfo toInfo(Tenant tenant) {
        return new AuthDtos.TenantInfo(tenant.getId(), tenant.getName(), tenant.getSlug(),
                tenant.getPlan(), tenant.getTimezone());
    }
}
