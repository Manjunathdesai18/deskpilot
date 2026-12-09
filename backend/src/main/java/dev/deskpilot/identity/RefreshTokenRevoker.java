package dev.deskpilot.identity;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import dev.deskpilot.identity.internal.RefreshToken;
import dev.deskpilot.identity.internal.RefreshTokenRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Refresh-token family revocation. Detection of reuse throws immediately, which would roll
 * back a revocation performed in the caller's transaction — so this lives in its own
 * {@code REQUIRES_NEW} transaction and survives the 401. A revoked family cannot mint new
 * sessions even though the error is returned to the client.
 */
@Component
public class RefreshTokenRevoker {

    private final RefreshTokenRepository refreshTokens;

    public RefreshTokenRevoker(RefreshTokenRepository refreshTokens) {
        this.refreshTokens = refreshTokens;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void revokeAll(UUID userId) {
        List<RefreshToken> active = refreshTokens.findByUserIdAndRevokedAtIsNull(userId);
        Instant now = Instant.now();
        active.forEach(token -> token.setRevokedAt(now));
        refreshTokens.saveAll(active);
    }
}
