package dev.deskpilot.identity;

import java.util.List;
import java.util.UUID;

import dev.deskpilot.identity.ApiKeyService.ApiKeyView;
import dev.deskpilot.identity.ApiKeyService.CreateApiKeyRequest;
import dev.deskpilot.identity.ApiKeyService.CreatedApiKey;
import dev.deskpilot.shared.security.AuthUser;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/api-keys")
@Tag(name = "API keys")
@PreAuthorize("hasRole('ADMIN')")
public class ApiKeyController {

    private final ApiKeyService apiKeyService;

    public ApiKeyController(ApiKeyService apiKeyService) {
        this.apiKeyService = apiKeyService;
    }

    @GetMapping
    public List<ApiKeyView> list(@AuthenticationPrincipal AuthUser user) {
        return apiKeyService.list(user.tenantId());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CreatedApiKey create(@AuthenticationPrincipal AuthUser user,
                                @Valid @RequestBody CreateApiKeyRequest request) {
        return apiKeyService.create(user, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revoke(@AuthenticationPrincipal AuthUser user, @PathVariable UUID id) {
        apiKeyService.revoke(user, id);
    }
}
