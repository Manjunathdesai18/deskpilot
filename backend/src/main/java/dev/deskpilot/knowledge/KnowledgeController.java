package dev.deskpilot.knowledge;

import java.util.List;
import java.util.UUID;

import dev.deskpilot.knowledge.KnowledgeService.ArticleRequest;
import dev.deskpilot.knowledge.KnowledgeService.ArticleView;
import dev.deskpilot.shared.security.AuthUser;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/knowledge")
@Tag(name = "Knowledge base")
public class KnowledgeController {

    private final KnowledgeService knowledgeService;

    public KnowledgeController(KnowledgeService knowledgeService) {
        this.knowledgeService = knowledgeService;
    }

    @GetMapping
    public List<ArticleView> list(@AuthenticationPrincipal AuthUser user) {
        return knowledgeService.list(user.tenantId());
    }

    @GetMapping("/{id}")
    public ArticleView get(@AuthenticationPrincipal AuthUser user, @PathVariable UUID id) {
        return knowledgeService.get(user.tenantId(), id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN','AGENT')")
    public ArticleView create(@AuthenticationPrincipal AuthUser user,
                              @Valid @RequestBody ArticleRequest request) {
        return knowledgeService.create(user.tenantId(), user, request);
    }

    @PatchMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','AGENT')")
    public ArticleView update(@AuthenticationPrincipal AuthUser user, @PathVariable UUID id,
                              @Valid @RequestBody ArticleRequest request) {
        return knowledgeService.update(user.tenantId(), user, id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('ADMIN')")
    public void delete(@AuthenticationPrincipal AuthUser user, @PathVariable UUID id) {
        knowledgeService.delete(user.tenantId(), user, id);
    }
}
