package dev.deskpilot.shared.realtime;

import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RealtimeEventRepository extends JpaRepository<RealtimeEvent, Long> {

    List<RealtimeEvent> findByTenantIdAndSeqGreaterThanOrderBySeqAsc(UUID tenantId, Long seq, Pageable pageable);
}
