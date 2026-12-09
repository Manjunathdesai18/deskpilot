package dev.deskpilot.tickets;

import dev.deskpilot.shared.error.ApiException;
import dev.deskpilot.shared.realtime.RealtimeService;
import dev.deskpilot.shared.realtime.RealtimeEventView;
import dev.deskpilot.shared.realtime.SseHub;
import dev.deskpilot.shared.security.AuthUser;
import dev.deskpilot.tickets.TicketDtos.StreamPresence;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping("/api/v1/tickets")
@Tag(name = "Real-time")
public class TicketStreamController {

    private final RealtimeService realtimeService;
    private final SseHub sseHub;

    public TicketStreamController(RealtimeService realtimeService, SseHub sseHub) {
        this.realtimeService = realtimeService;
        this.sseHub = sseHub;
    }

    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(@AuthenticationPrincipal AuthUser user,
                             @RequestHeader(value = "Last-Event-ID", required = false) String lastEventHeader,
                             @RequestParam(value = "lastEventId", required = false) Long lastEventId) {
        if (user == null) {
            throw ApiException.unauthorized("Authentication required.");
        }
        long after = lastEventId != null ? lastEventId : parseHeader(lastEventHeader);
        SseEmitter emitter = sseHub.register(user.tenantId(), user.userId());
        for (RealtimeEventView event : realtimeService.replay(user.tenantId(), after, 300)) {
            sseHub.send(emitter, event);
        }
        sseHub.sendReady(emitter);
        return emitter;
    }

    @GetMapping("/presence")
    public StreamPresence presence(@AuthenticationPrincipal AuthUser user) {
        return new StreamPresence(sseHub.online(user.tenantId()));
    }

    private long parseHeader(String header) {
        if (header == null || header.isBlank()) {
            return 0L;
        }
        try {
            return Long.parseLong(header);
        } catch (NumberFormatException ex) {
            return 0L;
        }
    }
}
