package com.northfork.ingest.repo;

import com.northfork.ingest.domain.IngestReject;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface IngestRejectRepository extends JpaRepository<IngestReject, Long> {
    List<IngestReject> findTop50ByTenantIdOrderByCreatedAtDesc(String tenantId);
    long countByTenantId(String tenantId);
}
