package com.northfork.ingest.repo;

import com.northfork.ingest.domain.ContactOutcome;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ContactOutcomeRepository extends JpaRepository<ContactOutcome, Long> {
    Optional<ContactOutcome> findByTenantIdAndIdempotencyKey(String tenantId, String idempotencyKey);
    List<ContactOutcome> findByTenantIdAndMemberIdOrderByContactedAtDesc(String tenantId, String memberId);
    Optional<ContactOutcome> findTopByTenantIdAndMemberIdOrderByContactedAtDesc(String tenantId, String memberId);
    long countByTenantId(String tenantId);
}
