package com.northfork.ingest.repo;

import com.northfork.ingest.domain.RecentClaim;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RecentClaimRepository extends JpaRepository<RecentClaim, Long> {
    boolean existsByTenantIdAndMemberIdAndCodeAndServiceDateAndNote(
            String tenantId, String memberId, String code, LocalDate serviceDate, String note);
    List<RecentClaim> findByTenantIdAndMemberId(String tenantId, String memberId);
    List<RecentClaim> findByTenantIdAndClosesGapTrue(String tenantId);
    long countByTenantId(String tenantId);
}
