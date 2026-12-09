package dev.deskpilot.identity;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import dev.deskpilot.audit.AuditService;
import dev.deskpilot.identity.AuthDtos.InviteUserRequest;
import dev.deskpilot.identity.AuthDtos.LoginRequest;
import dev.deskpilot.identity.AuthDtos.MeResponse;
import dev.deskpilot.identity.AuthDtos.SessionResponse;
import dev.deskpilot.identity.AuthDtos.TenantInfo;
import dev.deskpilot.identity.AuthDtos.TenantView;
import dev.deskpilot.identity.AuthDtos.TotpSetupResponse;
import dev.deskpilot.identity.AuthDtos.UpdateUserRequest;
import dev.deskpilot.identity.AuthDtos.UserListItem;
import dev.deskpilot.identity.AuthDtos.UserView;
import dev.deskpilot.identity.internal.RefreshToken;
import dev.deskpilot.identity.internal.RefreshTokenRepository;
import dev.deskpilot.identity.internal.Tenant;
import dev.deskpilot.identity.internal.TenantRepository;
import dev.deskpilot.identity.internal.UserAccount;
import dev.deskpilot.identity.internal.UserAccountRepository;
import dev.deskpilot.shared.error.ApiException;
import dev.deskpilot.shared.security.AuthUser;
import dev.deskpilot.shared.security.SecurityBeansConfig;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private final UserAccountRepository users;
    private final TenantRepository tenants;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final TotpService totpService;
    private final AuditService auditService;
    private final RefreshTokenRevoker refreshTokenRevoker;

    public AuthService(UserAccountRepository users, TenantRepository tenants,
                       RefreshTokenRepository refreshTokens, PasswordEncoder passwordEncoder,
                       JwtService jwtService, TotpService totpService, AuditService auditService,
                       RefreshTokenRevoker refreshTokenRevoker) {
        this.users = users;
        this.tenants = tenants;
        this.refreshTokens = refreshTokens;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.totpService = totpService;
        this.auditService = auditService;
        this.refreshTokenRevoker = refreshTokenRevoker;
    }

    @Transactional
    public SessionResponse login(LoginRequest request) {
        List<UserAccount> matches = users.findByEmailIgnoreCase(request.email().trim());
        if (request.tenantSlug() != null && !request.tenantSlug().isBlank()) {
            Tenant tenant = tenants.findBySlug(request.tenantSlug().trim())
                    .orElseThrow(() -> invalidCredentials());
            matches = matches.stream().filter(user -> user.getTenantId().equals(tenant.getId())).toList();
        }
        if (matches.isEmpty()) {
            throw invalidCredentials();
        }
        if (matches.size() > 1) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "tenant_slug_required",
                    "This email belongs to more than one workspace. Provide tenantSlug.");
        }
        UserAccount user = matches.get(0);
        if (!user.isActive() || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw invalidCredentials();
        }
        if (user.isTotpEnabled()) {
            if (request.totpCode() == null || request.totpCode().isBlank()) {
                throw new ApiException(HttpStatus.UNAUTHORIZED, "totp_required", "A TOTP code is required.");
            }
            if (!totpService.verify(user.getTotpSecret(), request.totpCode())) {
                throw new ApiException(HttpStatus.UNAUTHORIZED, "invalid_totp", "That TOTP code is not valid.");
            }
        }
        return issueSession(user);
    }

    @Transactional
    public SessionResponse refresh(String rawToken) {
        RefreshToken stored = refreshTokens.findByTokenHash(SecurityBeansConfig.sha256(rawToken))
                .orElseThrow(() -> ApiException.unauthorized("Refresh token is not valid."));
        if (stored.getRevokedAt() != null) {
            // Must commit independently: the exception below rolls back the outer transaction.
            refreshTokenRevoker.revokeAll(stored.getUserId());
            throw ApiException.unauthorized("Refresh token reuse detected. Please sign in again.");
        }
        if (stored.getExpiresAt().isBefore(Instant.now())) {
            throw ApiException.unauthorized("Refresh token has expired.");
        }
        UserAccount user = users.findById(stored.getUserId())
                .filter(UserAccount::isActive)
                .orElseThrow(() -> ApiException.unauthorized("Account is not active."));
        stored.setRevokedAt(Instant.now());
        refreshTokens.save(stored);
        return issueSession(user);
    }

    @Transactional
    public void logout(String rawToken) {
        refreshTokens.findByTokenHash(SecurityBeansConfig.sha256(rawToken))
                .filter(token -> token.getRevokedAt() == null)
                .ifPresent(token -> {
                    token.setRevokedAt(Instant.now());
                    refreshTokens.save(token);
                });
    }

    @Transactional(readOnly = true)
    public MeResponse me(AuthUser principal) {
        UserAccount user = requireUser(principal);
        Tenant tenant = tenants.findById(user.getTenantId())
                .orElseThrow(() -> ApiException.notFound("Workspace not found"));
        return new MeResponse(toView(user), toView(tenant));
    }

    @Transactional(readOnly = true)
    public List<UserListItem> listUsers(AuthUser principal) {
        return users.findByTenantIdOrderByDisplayNameAsc(principal.tenantId()).stream()
                .map(this::toListItem)
                .toList();
    }

    @Transactional
    public UserListItem invite(AuthUser principal, InviteUserRequest request) {
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        if (users.existsByTenantIdAndEmailIgnoreCase(principal.tenantId(), email)) {
            throw ApiException.conflict("A user with that email already exists in this workspace.");
        }
        UserAccount user = new UserAccount();
        user.setId(UUID.randomUUID());
        user.setTenantId(principal.tenantId());
        user.setEmail(email);
        user.setDisplayName(request.name().trim());
        user.setRole(request.role());
        user.setActive(true);
        user.setPasswordHash(passwordEncoder.encode(request.temporaryPassword()));
        user.setCreatedAt(Instant.now());
        users.save(user);
        auditService.record(principal.tenantId(), principal, "user.invited", "user", user.getId().toString(),
                Map.of("email", email, "role", request.role().name()));
        return toListItem(user);
    }

    @Transactional
    public UserListItem updateUser(AuthUser principal, UUID userId, UpdateUserRequest request) {
        UserAccount user = users.findByIdAndTenantId(userId, principal.tenantId())
                .orElseThrow(() -> ApiException.notFound("User not found"));
        if (user.getId().equals(principal.userId()) && Boolean.FALSE.equals(request.active())) {
            throw ApiException.badRequest("You cannot deactivate your own account.");
        }
        Map<String, Object> diff = new java.util.LinkedHashMap<>();
        if (request.role() != null && request.role() != user.getRole()) {
            diff.put("role", Map.of("from", user.getRole().name(), "to", request.role().name()));
            user.setRole(request.role());
        }
        if (request.active() != null && request.active() != user.isActive()) {
            diff.put("active", request.active());
            user.setActive(request.active());
            if (!request.active()) {
                revokeAll(user.getId());
            }
        }
        users.save(user);
        auditService.record(principal.tenantId(), principal, "user.updated", "user", userId.toString(), diff);
        return toListItem(user);
    }

    @Transactional
    public TotpSetupResponse setupTotp(AuthUser principal) {
        UserAccount user = requireUser(principal);
        if (user.isTotpEnabled()) {
            throw ApiException.conflict("TOTP is already enabled. Disable it first to rotate the secret.");
        }
        String secret = totpService.generateSecret();
        user.setTotpSecret(secret);
        users.save(user);
        return new TotpSetupResponse(secret, totpService.otpauthUrl(secret, user.getEmail()));
    }

    @Transactional
    public void enableTotp(AuthUser principal, String code) {
        UserAccount user = requireUser(principal);
        if (user.getTotpSecret() == null) {
            throw ApiException.badRequest("Start TOTP setup first.");
        }
        if (!totpService.verify(user.getTotpSecret(), code)) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "invalid_totp", "That TOTP code is not valid.");
        }
        user.setTotpEnabled(true);
        users.save(user);
        auditService.record(principal.tenantId(), principal, "auth.totp_enabled", "user", user.getId().toString(), Map.of());
    }

    @Transactional
    public void disableTotp(AuthUser principal, String code) {
        UserAccount user = requireUser(principal);
        if (user.isTotpEnabled() && !totpService.verify(user.getTotpSecret(), code)) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "invalid_totp", "That TOTP code is not valid.");
        }
        user.setTotpEnabled(false);
        user.setTotpSecret(null);
        users.save(user);
        auditService.record(principal.tenantId(), principal, "auth.totp_disabled", "user", user.getId().toString(), Map.of());
    }

    private SessionResponse issueSession(UserAccount user) {
        Tenant tenant = tenants.findById(user.getTenantId())
                .orElseThrow(() -> ApiException.notFound("Workspace not found"));
        AuthUser principal = new AuthUser(user.getId(), user.getTenantId(), user.getEmail(),
                user.getDisplayName(), user.getRole().name());
        String accessToken = jwtService.issue(principal);
        String rawRefresh = SecurityBeansConfig.randomToken(48);
        RefreshToken refresh = new RefreshToken();
        refresh.setId(UUID.randomUUID());
        refresh.setUserId(user.getId());
        refresh.setTokenHash(SecurityBeansConfig.sha256(rawRefresh));
        refresh.setCreatedAt(Instant.now());
        refresh.setExpiresAt(Instant.now().plusSeconds(jwtService.refreshTtlSeconds()));
        refreshTokens.save(refresh);
        return new SessionResponse(accessToken, rawRefresh, jwtService.accessTtlSeconds(),
                toView(user), toView(tenant));
    }

    private void revokeAll(UUID userId) {
        List<RefreshToken> active = refreshTokens.findByUserIdAndRevokedAtIsNull(userId);
        Instant now = Instant.now();
        active.forEach(token -> token.setRevokedAt(now));
        refreshTokens.saveAll(active);
    }

    private UserAccount requireUser(AuthUser principal) {
        if (principal == null || principal.userId() == null) {
            throw ApiException.unauthorized("Authentication required.");
        }
        return users.findByIdAndTenantId(principal.userId(), principal.tenantId())
                .filter(UserAccount::isActive)
                .orElseThrow(() -> ApiException.unauthorized("Account is not active."));
    }

    private UserView toView(UserAccount user) {
        return new UserView(user.getId(), user.getEmail(), user.getDisplayName(), user.getRole());
    }

    private TenantView toView(Tenant tenant) {
        return new TenantView(tenant.getId(), tenant.getName(), tenant.getSlug(), tenant.getPlan(), tenant.getTimezone());
    }

    private UserListItem toListItem(UserAccount user) {
        return new UserListItem(user.getId(), user.getEmail(), user.getDisplayName(), user.getRole(),
                user.isActive(), user.isTotpEnabled(), user.getCreatedAt());
    }

    private ApiException invalidCredentials() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "invalid_credentials", "Email or password is incorrect.");
    }
}
