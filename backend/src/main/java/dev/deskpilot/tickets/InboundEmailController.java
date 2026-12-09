package dev.deskpilot.tickets;

import dev.deskpilot.identity.TenantDirectory;
import dev.deskpilot.shared.error.ApiException;
import dev.deskpilot.shared.security.RateLimitService;
import dev.deskpilot.tickets.TicketDtos.InboundResult;
import dev.deskpilot.tickets.TicketDtos.InboundWebhookRequest;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/inbound")
@Tag(name = "Inbound email")
public class InboundEmailController {

    private final TicketService ticketService;
    private final TenantDirectory tenantDirectory;
    private final RateLimitService rateLimitService;

    public InboundEmailController(TicketService ticketService, TenantDirectory tenantDirectory,
                                  RateLimitService rateLimitService) {
        this.ticketService = ticketService;
        this.tenantDirectory = tenantDirectory;
        this.rateLimitService = rateLimitService;
    }

    @PostMapping("/email")
    public InboundResult webhook(@RequestHeader(value = "X-Inbound-Secret", required = false) String secret,
                                 @Valid @RequestBody InboundWebhookRequest request) {
        var tenantId = tenantDirectory.authenticateInbound(request.tenantSlug(), secret)
                .orElseThrow(() -> ApiException.unauthorized("Invalid inbound webhook credentials."));
        rateLimitService.check("inbound:" + tenantId, 120, 60);
        return ticketService.createInbound(tenantId, new TicketDtos.InboundEmailRequest(
                request.from(), request.fromName(), request.subject(), request.body(), request.messageId()),
                TicketSource.WEBHOOK);
    }
}
