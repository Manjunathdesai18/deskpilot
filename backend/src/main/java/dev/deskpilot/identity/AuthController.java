package dev.deskpilot.identity;

import java.util.List;

import dev.deskpilot.identity.AuthDtos.LoginRequest;
import dev.deskpilot.identity.AuthDtos.LogoutRequest;
import dev.deskpilot.identity.AuthDtos.MeResponse;
import dev.deskpilot.identity.AuthDtos.RefreshRequest;
import dev.deskpilot.identity.AuthDtos.SessionResponse;
import dev.deskpilot.identity.AuthDtos.TotpCodeRequest;
import dev.deskpilot.identity.AuthDtos.TotpSetupResponse;
import dev.deskpilot.identity.AuthDtos.TotpStatusResponse;
import dev.deskpilot.shared.security.AuthUser;
import dev.deskpilot.shared.security.RateLimitService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Authentication")
public class AuthController {

    private final AuthService authService;
    private final RateLimitService rateLimitService;

    public AuthController(AuthService authService, RateLimitService rateLimitService) {
        this.authService = authService;
        this.rateLimitService = rateLimitService;
    }

    @PostMapping("/login")
    public SessionResponse login(@Valid @RequestBody LoginRequest request, HttpServletRequest http) {
        rateLimitService.check("login:" + clientIp(http), 12, 60);
        return authService.login(request);
    }

    @PostMapping("/refresh")
    public SessionResponse refresh(@Valid @RequestBody RefreshRequest request, HttpServletRequest http) {
        rateLimitService.check("refresh:" + clientIp(http), 30, 60);
        return authService.refresh(request.refreshToken());
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(@Valid @RequestBody LogoutRequest request) {
        authService.logout(request.refreshToken());
    }

    @GetMapping("/me")
    public MeResponse me(@AuthenticationPrincipal AuthUser user) {
        return authService.me(user);
    }

    @PostMapping("/totp/setup")
    public TotpSetupResponse setupTotp(@AuthenticationPrincipal AuthUser user) {
        return authService.setupTotp(user);
    }

    @PostMapping("/totp/enable")
    public TotpStatusResponse enableTotp(@AuthenticationPrincipal AuthUser user,
                                         @Valid @RequestBody TotpCodeRequest request) {
        authService.enableTotp(user, request.code());
        return new TotpStatusResponse(true);
    }

    @PostMapping("/totp/disable")
    public TotpStatusResponse disableTotp(@AuthenticationPrincipal AuthUser user,
                                          @Valid @RequestBody TotpCodeRequest request) {
        authService.disableTotp(user, request.code());
        return new TotpStatusResponse(false);
    }

    private String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
