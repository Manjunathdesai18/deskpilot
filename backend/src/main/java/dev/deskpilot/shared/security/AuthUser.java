package dev.deskpilot.shared.security;

import java.util.UUID;

/**
 * Authenticated caller attached to the security context. API-key callers have a null userId.
 */
public record AuthUser(UUID userId, UUID tenantId, String email, String displayName, String role) {

    public boolean isAdmin() {
        return "ADMIN".equals(role);
    }

    public boolean canWrite() {
        return "ADMIN".equals(role) || "AGENT".equals(role);
    }

    public String actorEmail() {
        return email;
    }
}
