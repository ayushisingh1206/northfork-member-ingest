package com.northfork.ingest.repo;

import com.northfork.ingest.domain.MemberAuditEvent;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MemberAuditEventRepository extends JpaRepository<MemberAuditEvent, Long> {
    List<MemberAuditEvent> findTop50ByTenantIdAndMemberIdOrderByCreatedAtDesc(String tenantId, String memberId);
    long countByTenantId(String tenantId);
}
