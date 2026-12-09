package dev.deskpilot.ai;

import java.util.UUID;

import dev.deskpilot.shared.security.AuthUser;
import dev.deskpilot.tickets.TicketDtos.TicketDetail;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/tickets")
@Tag(name = "AI triage")
public class TriageController {

    private final TriageService triageService;

    public TriageController(TriageService triageService) {
        this.triageService = triageService;
    }

    @PostMapping("/{id}/triage")
    @PreAuthorize("hasAnyRole('ADMIN','AGENT')")
    public TicketDetail retriage(@AuthenticationPrincipal AuthUser user, @PathVariable UUID id) {
        return triageService.triage(user.tenantId(), id, true);
    }
}
