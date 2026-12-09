package dev.deskpilot.identity;

import java.util.List;
import java.util.UUID;

import dev.deskpilot.identity.AuthDtos.InviteUserRequest;
import dev.deskpilot.identity.AuthDtos.UpdateUserRequest;
import dev.deskpilot.identity.AuthDtos.UserListItem;
import dev.deskpilot.shared.security.AuthUser;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/users")
@Tag(name = "Team")
public class UserController {

    private final AuthService authService;

    public UserController(AuthService authService) {
        this.authService = authService;
    }

    @GetMapping
    public List<UserListItem> list(@AuthenticationPrincipal AuthUser user) {
        return authService.listUsers(user);
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public UserListItem invite(@AuthenticationPrincipal AuthUser user,
                               @Valid @RequestBody InviteUserRequest request) {
        return authService.invite(user, request);
    }

    @PatchMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public UserListItem update(@AuthenticationPrincipal AuthUser user, @PathVariable UUID id,
                               @Valid @RequestBody UpdateUserRequest request) {
        return authService.updateUser(user, id, request);
    }
}
