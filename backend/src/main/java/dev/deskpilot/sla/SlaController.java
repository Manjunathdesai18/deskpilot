package dev.deskpilot.sla;

import java.util.List;

import dev.deskpilot.shared.security.AuthUser;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/sla")
@Tag(name = "SLA")
public class SlaController {

    private final SlaService slaService;

    public SlaController(SlaService slaService) {
        this.slaService = slaService;
    }

    @GetMapping("/policies")
    public List<SlaService.PolicyView> policies(@AuthenticationPrincipal AuthUser user) {
        return slaService.listPolicies(user.tenantId());
    }
}
