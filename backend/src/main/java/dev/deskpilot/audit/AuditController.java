package dev.deskpilot.audit;

import java.util.List;

import dev.deskpilot.shared.security.AuthUser;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/audit")
public class AuditController {

    private final AuditService auditService;

    public AuditController(AuditService auditService) {
        this.auditService = auditService;
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public List<AuditService.AuditView> list(@AuthenticationPrincipal AuthUser user,
                                             @RequestParam(defaultValue = "50") int limit) {
        return auditService.list(user.tenantId(), limit);
    }
}
