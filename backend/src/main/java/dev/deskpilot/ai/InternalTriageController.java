package dev.deskpilot.ai;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.UUID;

import dev.deskpilot.shared.error.ApiException;
import dev.deskpilot.tickets.TicketDtos.TicketDetail;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/internal/tenants/{tenantId}/tickets")
@Tag(name = "Internal")
public class InternalTriageController {

    private final TriageService triageService;
    private final String internalToken;

    public InternalTriageController(TriageService triageService,
                                    @Value("${deskpilot.internal-token}") String internalToken) {
        this.triageService = triageService;
        this.internalToken = internalToken;
    }

    @PostMapping("/{ticketId}/triage")
    public TicketDetail triage(@PathVariable UUID tenantId, @PathVariable UUID ticketId,
                               @RequestHeader(value = "X-Internal-Token", required = false) String token,
                               @RequestParam(defaultValue = "false") boolean force) {
        if (token == null || !MessageDigest.isEqual(token.getBytes(StandardCharsets.UTF_8),
                internalToken.getBytes(StandardCharsets.UTF_8))) {
            throw ApiException.unauthorized("Invalid internal token.");
        }
        return triageService.triage(tenantId, ticketId, force);
    }
}
