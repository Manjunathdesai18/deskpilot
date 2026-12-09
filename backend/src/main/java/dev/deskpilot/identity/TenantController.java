package dev.deskpilot.identity;

import java.time.Instant;
import java.time.ZoneId;
import java.util.Map;
import java.util.UUID;

import dev.deskpilot.audit.AuditService;
import dev.deskpilot.identity.AuthDtos.TenantInfo;
import dev.deskpilot.identity.AuthDtos.UpdateTenantRequest;
import dev.deskpilot.identity.internal.Tenant;
import dev.deskpilot.identity.internal.TenantRepository;
import dev.deskpilot.shared.error.ApiException;
import dev.deskpilot.shared.security.AuthUser;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/tenant")
@Tag(name = "Workspace")
public class TenantController {

    private final TenantRepository tenants;
    private final TenantDirectory directory;
    private final AuditService auditService;

    public TenantController(TenantRepository tenants, TenantDirectory directory, AuditService auditService) {
        this.tenants = tenants;
        this.directory = directory;
        this.auditService = auditService;
    }

    @GetMapping
    public TenantInfo get(@AuthenticationPrincipal AuthUser user) {
        return directory.require(user.tenantId());
    }

    @PatchMapping
    @PreAuthorize("hasRole('ADMIN')")
    public TenantInfo update(@AuthenticationPrincipal AuthUser user,
                             @Valid @RequestBody UpdateTenantRequest request) {
        Tenant tenant = tenants.findById(user.tenantId())
                .orElseThrow(() -> ApiException.notFound("Workspace not found"));
        try {
            ZoneId.of(request.timezone());
        } catch (Exception ex) {
            throw ApiException.badRequest("Unknown timezone: " + request.timezone());
        }
        Map<String, Object> diff = Map.of(
                "name", Map.of("from", tenant.getName(), "to", request.name()),
                "timezone", Map.of("from", tenant.getTimezone(), "to", request.timezone()));
        tenant.setName(request.name().trim());
        tenant.setTimezone(request.timezone());
        tenant.setCreatedAt(tenant.getCreatedAt() == null ? Instant.now() : tenant.getCreatedAt());
        tenants.save(tenant);
        auditService.record(user.tenantId(), user, "tenant.updated", "tenant", tenant.getId().toString(), diff);
        return directory.require(user.tenantId());
    }
}
