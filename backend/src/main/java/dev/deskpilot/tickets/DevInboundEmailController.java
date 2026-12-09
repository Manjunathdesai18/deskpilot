package dev.deskpilot.tickets;

import dev.deskpilot.identity.TenantDirectory;
import dev.deskpilot.shared.error.ApiException;
import dev.deskpilot.shared.security.RateLimitService;
import dev.deskpilot.tickets.TicketDtos.InboundEmailRequest;
import dev.deskpilot.tickets.TicketDtos.InboundResult;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/dev")
@ConditionalOnProperty(name = "deskpilot.dev-endpoints-enabled", havingValue = "true")
@Tag(name = "Development")
public class DevInboundEmailController {

    private final TicketService ticketService;
    private final TenantDirectory tenantDirectory;
    private final RateLimitService rateLimitService;
    private final String demoTenantSlug;

    public DevInboundEmailController(TicketService ticketService, TenantDirectory tenantDirectory,
                                     RateLimitService rateLimitService,
                                     @Value("${deskpilot.demo-tenant-slug:demo}") String demoTenantSlug) {
        this.ticketService = ticketService;
        this.tenantDirectory = tenantDirectory;
        this.rateLimitService = rateLimitService;
        this.demoTenantSlug = demoTenantSlug;
    }

    @PostMapping("/inbound-email")
    public InboundResult simulateInbound(@Valid @RequestBody InboundEmailRequest request,
                                         HttpServletRequest http) {
        rateLimitService.check("dev-inbound:" + http.getRemoteAddr(), 60, 60);
        var tenant = tenantDirectory.findBySlug(demoTenantSlug)
                .orElseThrow(() -> ApiException.notFound("Demo workspace is not seeded"));
        return ticketService.createInbound(tenant.id(), request, TicketSource.EMAIL);
    }
}
