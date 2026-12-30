package com.northfork.ingest.repo;

import com.northfork.ingest.domain.GoldenMember;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface GoldenMemberRepository extends JpaRepository<GoldenMember, Long> {
    Optional<GoldenMember> findByTenantIdAndMemberId(String tenantId, String memberId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from GoldenMember m where m.tenantId = :tenantId and m.memberId = :memberId")
    Optional<GoldenMember> findByTenantIdAndMemberIdForUpdate(
            @Param("tenantId") String tenantId,
            @Param("memberId") String memberId);

    List<GoldenMember> findByTenantId(String tenantId);
    List<GoldenMember> findByTenantIdAndCareManagerIgnoreCase(String tenantId, String careManager);
    long countByTenantId(String tenantId);
    long countByTenantIdAndContactableTrue(String tenantId);
    long countByTenantIdAndContactableFalse(String tenantId);
    long countByTenantIdAndDeceasedDateIsNotNull(String tenantId);
    long countByTenantIdAndDoNotContactTrue(String tenantId);
}
