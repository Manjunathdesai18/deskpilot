package dev.deskpilot.identity;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class AuthDtos {

    private AuthDtos() {
    }

    public record LoginRequest(
            @NotBlank @Email String email,
            @NotBlank String password,
            String tenantSlug,
            String totpCode) {
    }

    public record RefreshRequest(@NotBlank String refreshToken) {
    }

    public record LogoutRequest(@NotBlank String refreshToken) {
    }

    public record UserView(UUID id, String email, String name, Role role) {
    }

    public record TenantView(UUID id, String name, String slug, String plan, String timezone) {
    }

    public record SessionResponse(String accessToken, String refreshToken, long expiresIn,
                                  UserView user, TenantView tenant) {
    }

    public record MeResponse(UserView user, TenantView tenant) {
    }

    public record InviteUserRequest(
            @NotBlank @Email String email,
            @NotBlank String name,
            @NotNull Role role,
            @NotBlank @Size(min = 8, max = 100) String temporaryPassword) {
    }

    public record UpdateUserRequest(Role role, Boolean active) {
    }

    public record UserListItem(UUID id, String email, String name, Role role, boolean active,
                               boolean totpEnabled, Instant createdAt) {
    }

    public record TotpSetupResponse(String secret, String otpauthUrl) {
    }

    public record TotpCodeRequest(@NotBlank String code) {
    }

    public record TotpStatusResponse(boolean enabled) {
    }

    public record TenantInfo(UUID id, String name, String slug, String plan, String timezone) {
    }

    public record UpdateTenantRequest(@NotBlank @Size(max = 120) String name,
                                      @NotBlank String timezone) {
    }

    public record UserList(List<UserListItem> items) {
    }
}
