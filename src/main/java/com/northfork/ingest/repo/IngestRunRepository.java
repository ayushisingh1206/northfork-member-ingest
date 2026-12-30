package com.northfork.ingest.repo;

import com.northfork.ingest.domain.IngestRun;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface IngestRunRepository extends JpaRepository<IngestRun, Long> {
    Optional<IngestRun> findByTenantIdAndIdempotencyKey(String tenantId, String idempotencyKey);
    List<IngestRun> findTop20ByTenantIdOrderByStartedAtDesc(String tenantId);
}
