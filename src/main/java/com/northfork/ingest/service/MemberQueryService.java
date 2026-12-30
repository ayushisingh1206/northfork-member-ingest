package com.northfork.ingest.service;

import com.northfork.ingest.domain.ContactOutcome;
import com.northfork.ingest.domain.GoldenMember;
import com.northfork.ingest.domain.IngestReject;
import com.northfork.ingest.domain.IngestRun;
import com.northfork.ingest.domain.MemberAuditEvent;
import com.northfork.ingest.domain.RecentClaim;
import com.northfork.ingest.repo.ContactOutcomeRepository;
import com.northfork.ingest.repo.GoldenMemberRepository;
import com.northfork.ingest.repo.IngestRejectRepository;
import com.northfork.ingest.repo.IngestRunRepository;
import com.northfork.ingest.repo.MemberAuditEventRepository;
import com.northfork.ingest.repo.RecentClaimRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class MemberQueryService {

    private final GoldenMemberRepository memberRepo;
    private final RecentClaimRepository claimRepo;
    private final ContactOutcomeRepository outcomeRepo;
    private final MemberAuditEventRepository auditRepo;
    private final IngestRunRepository runRepo;
    private final IngestRejectRepository rejectRepo;
    private final String tenantId;

    public record MemberView(
            String memberId, String firstName, String lastName, String sex, Integer birthYear,
            String preferredLanguage, String phoneRaw, String phoneNormalized, boolean phoneValid,
            boolean reachable, String careManager, String riskLevel, int riskRank,
            List<String> sourceOpenGaps, List<String> closedGaps, List<String> openGaps,
            int openGapsCount, Instant lastContactAt, String lastContactOutcome,
            String lastContactSource, boolean prefPhone, boolean prefSms, boolean doNotContact,
            LocalDate deceasedDate, boolean contactable, String suppressionReason,
            Integer priorityRank, Integer priorityScore, LocalDate snapshotDate,
            String sourceSchemaVersion, Instant updatedAt
    ) {}

    public record MemberDetailView(
            MemberView member, List<RecentClaim> claims,
            List<ContactOutcome> outcomes, List<MemberAuditEvent> auditEvents
    ) {}

    public record CareManagerSummary(
            String careManager, long total, long contactable, long reachable, long suppressed, long openGapMembers
    ) {}

    public record SystemSummary(
            String tenantId, long totalMembers, long contactableMembers, long suppressedMembers,
            long deceasedCount, long doNotContactCount, long noChannelCount,
            long invalidPhoneCount, long wrongNumberCount, long totalClaims,
            long totalOutcomes, long totalRejects, List<CareManagerSummary> careManagers,
            IngestRun latestRun
    ) {}

    public MemberQueryService(
            GoldenMemberRepository memberRepo,
            RecentClaimRepository claimRepo,
            ContactOutcomeRepository outcomeRepo,
            MemberAuditEventRepository auditRepo,
            IngestRunRepository runRepo,
            IngestRejectRepository rejectRepo,
            @Value("${app.tenant-id:northfork-aco}") String tenantId) {
        this.memberRepo = memberRepo;
        this.claimRepo = claimRepo;
        this.outcomeRepo = outcomeRepo;
        this.auditRepo = auditRepo;
        this.runRepo = runRepo;
        this.rejectRepo = rejectRepo;
        this.tenantId = tenantId;
    }

    public List<MemberView> listMembers(String careManager, Boolean contactable, String riskLevel, int page, int size) {
        List<GoldenMember> base = (careManager == null || careManager.isBlank())
                ? memberRepo.findByTenantId(tenantId)
                : memberRepo.findByTenantIdAndCareManagerIgnoreCase(tenantId, careManager.trim());

        Instant now = Instant.now();
        List<GoldenMember> filtered = base.stream()
                .filter(m -> contactable == null || m.isContactable() == contactable)
                .filter(m -> riskLevel == null || riskLevel.isBlank() || m.getRiskLevel().equalsIgnoreCase(riskLevel.trim()))
                .sorted(Comparator.comparing(GoldenMember::getMemberId))
                .toList();

        int safeSize = Math.max(1, Math.min(size, 200));
        int safePage = Math.max(1, page);
        int from = Math.min((safePage - 1) * safeSize, filtered.size());
        int to = Math.min(from + safeSize, filtered.size());

        List<MemberView> out = new ArrayList<>();
        for (GoldenMember m : filtered.subList(from, to)) {
            out.add(toView(m, null, MergePolicy.priorityScore(m, now)));
        }
        return out;
    }

    public List<MemberView> getPrioritizedList(String careManager, boolean onlyReachable, int limit) {
        List<GoldenMember> base = (careManager == null || careManager.isBlank())
                ? memberRepo.findByTenantId(tenantId)
                : memberRepo.findByTenantIdAndCareManagerIgnoreCase(tenantId, careManager.trim());

        Instant now = Instant.now();
        List<GoldenMember> eligible = base.stream()
                .filter(GoldenMember::isContactable)
                .filter(m -> m.getOpenGapsCount() > 0)
                .filter(m -> !onlyReachable || MergePolicy.isReachable(m))
                .sorted(MergePolicy.priorityComparator())
                .toList();

        int max = Math.max(1, Math.min(limit, 500));
        List<MemberView> out = new ArrayList<>();
        int rank = 1;
        for (GoldenMember m : eligible) {
            if (out.size() >= max) break;
            out.add(toView(m, rank++, MergePolicy.priorityScore(m, now)));
        }
        return out;
    }

    public List<MemberView> getSuppressedMembers() {
        Instant now = Instant.now();
        return memberRepo.findByTenantId(tenantId).stream()
                .filter(m -> !m.isContactable())
                .sorted(Comparator.comparing(GoldenMember::getSuppressionReason, Comparator.nullsLast(String::compareTo))
                        .thenComparing(GoldenMember::getMemberId))
                .map(m -> toView(m, null, MergePolicy.priorityScore(m, now)))
                .toList();
    }

    public MemberDetailView getMemberDetail(String memberId) {
        GoldenMember m = memberRepo.findByTenantIdAndMemberId(tenantId, memberId.trim())
                .orElseThrow(() -> new ApiExceptions.NotFoundException("Member not found: " + memberId));
        MemberView view = toView(m, null, MergePolicy.priorityScore(m, Instant.now()));
        return new MemberDetailView(
                view,
                claimRepo.findByTenantIdAndMemberId(tenantId, m.getMemberId()),
                outcomeRepo.findByTenantIdAndMemberIdOrderByContactedAtDesc(tenantId, m.getMemberId()),
                auditRepo.findTop50ByTenantIdAndMemberIdOrderByCreatedAtDesc(tenantId, m.getMemberId())
        );
    }

    public SystemSummary getSummary() {
        List<GoldenMember> all = memberRepo.findByTenantId(tenantId);
        long contactable = 0, suppressed = 0, deceased = 0, dnc = 0, noChannel = 0, badPhone = 0, wrongNum = 0;
        Map<String, long[]> cmMap = new LinkedHashMap<>();

        for (GoldenMember m : all) {
            long[] stats = cmMap.computeIfAbsent(m.getCareManager(), k -> new long[5]);
            stats[0]++;
            if (m.isContactable()) {
                contactable++;
                stats[1]++;
                if (MergePolicy.isReachable(m)) stats[2]++;
                if (m.getOpenGapsCount() > 0) stats[4]++;
            } else {
                suppressed++;
                stats[3]++;
                if ("DECEASED".equals(m.getSuppressionReason())) deceased++;
                else if ("DO_NOT_CONTACT".equals(m.getSuppressionReason())) dnc++;
                else if ("NO_CONSENTED_CHANNEL".equals(m.getSuppressionReason())) noChannel++;
            }
            if (!m.isPhoneValid()) badPhone++;
            if ("wrong_number".equalsIgnoreCase(m.getLastContactOutcome())) wrongNum++;
        }

        List<CareManagerSummary> cms = cmMap.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .map(e -> new CareManagerSummary(e.getKey(), e.getValue()[0], e.getValue()[1],
                        e.getValue()[2], e.getValue()[3], e.getValue()[4]))
                .toList();

        List<IngestRun> runs = runRepo.findTop20ByTenantIdOrderByStartedAtDesc(tenantId);
        IngestRun latest = runs.isEmpty() ? null : runs.get(0);

        return new SystemSummary(
                tenantId, all.size(), contactable, suppressed, deceased, dnc, noChannel,
                badPhone, wrongNum, claimRepo.countByTenantId(tenantId),
                outcomeRepo.countByTenantId(tenantId), rejectRepo.countByTenantId(tenantId),
                cms, latest
        );
    }

    public List<ContactOutcome> listOutcomes(String memberId) {
        if (memberId != null && !memberId.isBlank()) {
            return outcomeRepo.findByTenantIdAndMemberIdOrderByContactedAtDesc(tenantId, memberId.trim());
        }
        return outcomeRepo.findAll(Sort.by(Sort.Direction.DESC, "contactedAt")).stream()
                .filter(o -> tenantId.equals(o.getTenantId()))
                .limit(100)
                .toList();
    }

    public List<IngestRun> listRuns() {
        return runRepo.findTop20ByTenantIdOrderByStartedAtDesc(tenantId);
    }

    public List<IngestReject> listRejects() {
        return rejectRepo.findTop50ByTenantIdOrderByCreatedAtDesc(tenantId);
    }

    private MemberView toView(GoldenMember m, Integer priorityRank, int score) {
        return new MemberView(
                m.getMemberId(), m.getFirstName(), m.getLastName(), m.getSex(), m.getBirthYear(),
                m.getPreferredLanguage(), m.getPhoneRaw(), m.getPhoneNormalized(), m.isPhoneValid(),
                MergePolicy.isReachable(m), m.getCareManager(), m.getRiskLevel(), m.getRiskRank(),
                MergePolicy.parseGapCsv(m.getSourceOpenGaps()), MergePolicy.parseGapCsv(m.getClosedGaps()),
                MergePolicy.parseGapCsv(m.getOpenGaps()), m.getOpenGapsCount(),
                m.getLastContactAt(), m.getLastContactOutcome(), m.getLastContactSource(),
                m.isPrefPhone(), m.isPrefSms(), m.isDoNotContact(), m.getDeceasedDate(),
                m.isContactable(), m.getSuppressionReason(), priorityRank, score,
                m.getSnapshotDate(), m.getSourceSchemaVersion(), m.getUpdatedAt()
        );
    }
}
