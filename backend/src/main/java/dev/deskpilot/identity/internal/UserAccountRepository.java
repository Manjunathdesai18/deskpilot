package dev.deskpilot.identity.internal;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface UserAccountRepository extends JpaRepository<UserAccount, UUID> {

    List<UserAccount> findByEmailIgnoreCase(String email);

    Optional<UserAccount> findByIdAndTenantId(UUID id, UUID tenantId);

    Optional<UserAccount> findByTenantIdAndEmailIgnoreCase(UUID tenantId, String email);

    List<UserAccount> findByTenantIdOrderByDisplayNameAsc(UUID tenantId);

    List<UserAccount> findByTenantIdAndActiveTrueOrderByDisplayNameAsc(UUID tenantId);

    boolean existsByTenantIdAndEmailIgnoreCase(UUID tenantId, String email);
}
