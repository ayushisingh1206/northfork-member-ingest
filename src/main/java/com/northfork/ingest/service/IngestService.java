package com.northfork.ingest.service;

import com.northfork.ingest.adapter.CanonicalClaimRecord;
import com.northfork.ingest.adapter.CanonicalMemberRecord;
import com.northfork.ingest.adapter.RejectedRecord;
import com.northfork.ingest.adapter.SourceBatch;
import com.northfork.ingest.adapter.SourceExportAdapter;
import com.northfork.ingest.domain.GoldenMember;
import com.northfork.ingest.domain.IngestReject;
import com.northfork.ingest.domain.IngestRun;
import com.northfork.ingest.domain.MemberAuditEvent;
import com.northfork.ingest.domain.RecentClaim;
import com.northfork.ingest.repo.GoldenMemberRepository;
import com.northfork.ingest.repo.IngestRejectRepository;
import com.northfork.ingest.repo.IngestRunRepository;
import com.northfork.ingest.repo.MemberAuditEventRepository;
import com.northfork.ingest.repo.RecentClaimRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.locks.ReentrantLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class IngestService {

    private static final Logger log = LoggerFactory.getLogger(IngestService.class);
    private final ReentrantLock ingestLock = new ReentrantLock();

    private final List<SourceExportAdapter> adapters;
    private final GoldenMemberRepository memberRepo;
    private final RecentClaimRepository claimRepo;
    private final IngestRunRepository runRepo;
    private final IngestRejectRepository rejectRepo;
    private final MemberAuditEventRepository auditRepo;
    private final IngestProperties properties;
    private final String tenantId;
    private final String defaultDataDir;

    public record IngestResult(IngestRun run, boolean replayed) {}

    public static class VersionDisabledException extends RuntimeException {
        public VersionDisabledException(String message) {
            super(message);
        }
    }

    private static final class GapCodeSet {
        final Set<String> codes = new HashSet<>();
    }

    public IngestService(
            List<SourceExportAdapter> adapters,
            GoldenMemberRepository memberRepo,
            RecentClaimRepository claimRepo,
            IngestRunRepository runRepo,
            IngestRejectRepository rejectRepo,
            MemberAuditEventRepository auditRepo,
            IngestProperties properties,
            @Value("${app.tenant-id:northfork-aco}") String tenantId,
            @Value("${app.data-dir:classpath:data}") String defaultDataDir) {
        this.adapters = adapters;
        this.memberRepo = memberRepo;
        this.claimRepo = claimRepo;
        this.runRepo = runRepo;
        this.rejectRepo = rejectRepo;
        this.auditRepo = auditRepo;
        this.properties = properties;
        this.tenantId = tenantId;
        this.defaultDataDir = defaultDataDir;
    }

    public boolean isVersionEnabled(String sourceVersion) {
        String v = normalizeVersion(sourceVersion);
        if ("v1".equals(v)) {
            return properties.isV1IngestEnabled();
        }
        if ("v2".equals(v)) {
            return properties.isV2IngestEnabled();
        }
        return true;
    }

    private String normalizeVersion(String sourceVersion) {
        return (sourceVersion == null || sourceVersion.isBlank()) ? "v1" : sourceVersion.trim().toLowerCase(Locale.ROOT);
    }

    @Transactional
    public IngestResult runIngest(String sourceVersion, String dataDirOverride, String idempotencyKey) {
        ingestLock.lock();
        try {
            String cleanKey = (idempotencyKey != null && !idempotencyKey.isBlank()) ? idempotencyKey.trim() : null;
            String version = normalizeVersion(sourceVersion);

            if (!isVersionEnabled(version)) {
                log.warn("ingest_rejected_version_disabled tenant={} version={} idempotency_key={}", tenantId, version, cleanKey);
                throw new VersionDisabledException("Source schema version is disabled by feature flag: " + version);
            }

            if (cleanKey != null) {
                Optional<IngestRun> existing = runRepo.findByTenantIdAndIdempotencyKey(tenantId, cleanKey);
                if (existing.isPresent()) {
                    log.info("ingest_replayed tenant={} run_id={} idempotency_key={}", tenantId, existing.get().getRunId(), cleanKey);
                    return new IngestResult(existing.get(), true);
                }
            }

            SourceExportAdapter adapter = adapters.stream()
                    .filter(a -> a.version().equalsIgnoreCase(version))
                    .findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("Unsupported source schema version: " + version));

            String location = (dataDirOverride == null || dataDirOverride.isBlank()) ? defaultDataDir : dataDirOverride.trim();
            Instant startedAt = Instant.now();
            String runId = "run-" + UUID.randomUUID().toString().substring(0, 8);

            SourceBatch batch = adapter.loadFromLocation(location);
            int rejectsSaved = saveRejects(runId, batch.rejects(), startedAt);
            int claimsIngested = ingestClaims(batch.claims(), startedAt);

            Map<String, GapCodeSet> closedByMember = loadClosedGapIndex();

            int inserted = 0;
            int updated = 0;
            int unchanged = 0;
            int totalGapsClosed = 0;

            for (CanonicalMemberRecord rec : batch.members()) {
                GapCodeSet memberClosed = closedByMember.get(rec.memberId());
                List<String> closedList = new ArrayList<>();
                List<String> remainingList = new ArrayList<>();
                for (String gap : rec.openGaps()) {
                    if (memberClosed != null && memberClosed.codes.contains(gap)) {
                        closedList.add(gap);
                    } else {
                        remainingList.add(gap);
                    }
                }
                totalGapsClosed += closedList.size();

                String sourceCsv = MergePolicy.toGapCsv(rec.openGaps());
                String closedCsv = MergePolicy.toGapCsv(closedList);
                String openCsv = MergePolicy.toGapCsv(remainingList);
                int openCount = MergePolicy.parseGapCsv(openCsv).size();

                MergePolicy.PhoneResult phone = MergePolicy.normalizePhone(rec.phoneRaw());
                int rank = MergePolicy.riskRank(rec.riskLevel());
                Instant incomingUpdatedAt = resolveIncomingUpdatedAt(rec);

                Optional<GoldenMember> existingOpt = memberRepo.findByTenantIdAndMemberIdForUpdate(tenantId, rec.memberId());
                if (existingOpt.isEmpty()) {
                    MergePolicy.ComplianceResult compliance = MergePolicy.evaluateCompliance(
                            rec.deceasedDate(), rec.doNotContact(), rec.prefPhone(), rec.prefSms());
                    GoldenMember m = new GoldenMember();
                    m.setTenantId(tenantId);
                    m.setMemberId(rec.memberId());
                    applyFullFields(m, rec, incomingUpdatedAt, phone, compliance, rank, sourceCsv, closedCsv, openCsv, openCount,
                            rec.deceasedDate(), rec.doNotContact(), rec.prefPhone(), rec.prefSms(), true);
                    m.setCreatedAt(startedAt);
                    m.setUpdatedAt(startedAt);
                    memberRepo.save(m);
                    saveAudit(rec.memberId(), "MEMBER_INGESTED",
                            "run=" + runId + ",version=" + rec.schemaVersion() + ",contactable=" + compliance.contactable() + ",open_gaps=" + openCount,
                            startedAt);
                    inserted++;
                } else {
                    GoldenMember m = existingOpt.get();
                    Instant existingUpdatedAt = resolveExistingUpdatedAt(m);
                    boolean isStale = incomingUpdatedAt != null && existingUpdatedAt != null && incomingUpdatedAt.isBefore(existingUpdatedAt);

                    LocalDate effectiveDeceasedDate = m.getDeceasedDate() != null ? m.getDeceasedDate() : rec.deceasedDate();
                    boolean effectiveDoNotContact = m.isDoNotContact() || rec.doNotContact();

                    boolean changed;
                    MergePolicy.ComplianceResult compliance;
                    if (isStale) {
                        log.info("ingest_stale_record_skipped tenant={} member_id={} incoming_version={} incoming_updated_at={} existing_version={} existing_updated_at={}",
                                tenantId, rec.memberId(), rec.schemaVersion(), incomingUpdatedAt, m.getSourceSchemaVersion(), existingUpdatedAt);
                        compliance = MergePolicy.evaluateCompliance(effectiveDeceasedDate, effectiveDoNotContact, m.isPrefPhone(), m.isPrefSms());
                        changed = applyStickyAndContactOnly(m, rec, effectiveDeceasedDate, effectiveDoNotContact, compliance);
                    } else {
                        boolean effectivePrefPhone = "v2".equalsIgnoreCase(rec.schemaVersion()) && !effectiveDoNotContact
                                ? (rec.prefPhone() || m.isPrefPhone()) : rec.prefPhone();
                        boolean effectivePrefSms = "v2".equalsIgnoreCase(rec.schemaVersion()) && !effectiveDoNotContact
                                ? m.isPrefSms() : rec.prefSms();
                        compliance = MergePolicy.evaluateCompliance(effectiveDeceasedDate, effectiveDoNotContact, effectivePrefPhone, effectivePrefSms);
                        changed = applyFullFields(m, rec, incomingUpdatedAt, phone, compliance, rank, sourceCsv, closedCsv, openCsv, openCount,
                                effectiveDeceasedDate, effectiveDoNotContact, effectivePrefPhone, effectivePrefSms, false);
                    }

                    if (changed) {
                        m.setUpdatedAt(startedAt);
                        memberRepo.save(m);
                        saveAudit(rec.memberId(), "MEMBER_UPDATED",
                                "run=" + runId + ",version=" + m.getSourceSchemaVersion() + ",contactable=" + compliance.contactable() + ",open_gaps=" + m.getOpenGapsCount(),
                                startedAt);
                        updated++;
                    } else {
                        unchanged++;
                    }
                }
            }

            IngestRun run = new IngestRun();
            run.setRunId(runId);
            run.setTenantId(tenantId);
            run.setIdempotencyKey(cleanKey);
            run.setSourceVersion(batch.schemaVersion());
            run.setStatus("COMPLETED");
            run.setMembersRead(batch.members().size());
            run.setMembersInserted(inserted);
            run.setMembersUpdated(updated);
            run.setMembersUnchanged(unchanged);
            run.setClaimsRead(claimsIngested);
            run.setGapsClosed(totalGapsClosed);
            run.setRecordsRejected(rejectsSaved);
            run.setStartedAt(startedAt);
            run.setCompletedAt(Instant.now());
            runRepo.save(run);

            log.info("ingest_completed tenant={} run_id={} version={} read={} inserted={} updated={} unchanged={} claims={} gaps_closed={} rejects={}",
                    tenantId, runId, version, batch.members().size(), inserted, updated, unchanged, claimsIngested, totalGapsClosed, rejectsSaved);

            return new IngestResult(run, false);
        } finally {
            ingestLock.unlock();
        }
    }

    private Instant resolveIncomingUpdatedAt(CanonicalMemberRecord rec) {
        if (rec.sourceUpdatedAt() != null) {
            return rec.sourceUpdatedAt();
        }
        if ("v1".equalsIgnoreCase(rec.schemaVersion())) {
            return properties.v1BaselineInstant();
        }
        if (rec.snapshotDate() != null) {
            return rec.snapshotDate().atStartOfDay(ZoneOffset.UTC).toInstant();
        }
        return null;
    }

    private Instant resolveExistingUpdatedAt(GoldenMember m) {
        if (m.getSourceUpdatedAt() != null) {
            return m.getSourceUpdatedAt();
        }
        if ("v1".equalsIgnoreCase(m.getSourceSchemaVersion())) {
            return properties.v1BaselineInstant();
        }
        if (m.getSnapshotDate() != null) {
            return m.getSnapshotDate().atStartOfDay(ZoneOffset.UTC).toInstant();
        }
        return null;
    }

    private boolean applyStickyAndContactOnly(
            GoldenMember m,
            CanonicalMemberRecord rec,
            LocalDate effectiveDeceasedDate,
            boolean effectiveDoNotContact,
            MergePolicy.ComplianceResult compliance) {
        boolean changed = false;
        if (m.isDoNotContact() != effectiveDoNotContact) {
            m.setDoNotContact(effectiveDoNotContact);
            changed = true;
        }
        if (!Objects.equals(m.getDeceasedDate(), effectiveDeceasedDate)) {
            m.setDeceasedDate(effectiveDeceasedDate);
            changed = true;
        }
        if (m.isContactable() != compliance.contactable()) {
            m.setContactable(compliance.contactable());
            changed = true;
        }
        if (!Objects.equals(m.getSuppressionReason(), compliance.suppressionReason())) {
            m.setSuppressionReason(compliance.suppressionReason());
            changed = true;
        }
        if (updateLastContactIfNewer(m, rec)) {
            changed = true;
        }
        return changed;
    }

    private boolean applyFullFields(
            GoldenMember m,
            CanonicalMemberRecord rec,
            Instant incomingUpdatedAt,
            MergePolicy.PhoneResult phone,
            MergePolicy.ComplianceResult compliance,
            int rank,
            String sourceCsv,
            String closedCsv,
            String openCsv,
            int openCount,
            LocalDate effectiveDeceasedDate,
            boolean effectiveDoNotContact,
            boolean effectivePrefPhone,
            boolean effectivePrefSms,
            boolean isNew) {
        boolean changed = isNew;
        if (!Objects.equals(m.getFirstName(), rec.firstName())) { m.setFirstName(rec.firstName()); changed = true; }
        if (!Objects.equals(m.getLastName(), rec.lastName())) { m.setLastName(rec.lastName()); changed = true; }
        if (!Objects.equals(m.getSex(), rec.sex())) { m.setSex(rec.sex()); changed = true; }
        if (!Objects.equals(m.getBirthYear(), rec.birthYear())) { m.setBirthYear(rec.birthYear()); changed = true; }
        if (!Objects.equals(m.getPreferredLanguage(), rec.preferredLanguage())) { m.setPreferredLanguage(rec.preferredLanguage()); changed = true; }
        if (!Objects.equals(m.getPhoneRaw(), rec.phoneRaw())) { m.setPhoneRaw(rec.phoneRaw()); changed = true; }
        if (!Objects.equals(m.getPhoneNormalized(), phone.normalized())) { m.setPhoneNormalized(phone.normalized()); changed = true; }
        if (m.isPhoneValid() != phone.valid()) { m.setPhoneValid(phone.valid()); changed = true; }
        if (!Objects.equals(m.getCareManager(), rec.careManager())) { m.setCareManager(rec.careManager()); changed = true; }
        if (!Objects.equals(m.getRiskLevel(), rec.riskLevel())) { m.setRiskLevel(rec.riskLevel()); changed = true; }
        if (m.getRiskRank() != rank) { m.setRiskRank(rank); changed = true; }
        if (!Objects.equals(m.getSourceOpenGaps(), sourceCsv)) { m.setSourceOpenGaps(sourceCsv); changed = true; }
        if (!Objects.equals(m.getClosedGaps(), closedCsv)) { m.setClosedGaps(closedCsv); changed = true; }
        if (!Objects.equals(m.getOpenGaps(), openCsv)) { m.setOpenGaps(openCsv); changed = true; }
        if (m.getOpenGapsCount() != openCount) { m.setOpenGapsCount(openCount); changed = true; }
        if (m.isPrefPhone() != effectivePrefPhone) { m.setPrefPhone(effectivePrefPhone); changed = true; }
        if (m.isPrefSms() != effectivePrefSms) { m.setPrefSms(effectivePrefSms); changed = true; }
        if (m.isDoNotContact() != effectiveDoNotContact) { m.setDoNotContact(effectiveDoNotContact); changed = true; }
        if (!Objects.equals(m.getDeceasedDate(), effectiveDeceasedDate)) { m.setDeceasedDate(effectiveDeceasedDate); changed = true; }
        if (m.isContactable() != compliance.contactable()) { m.setContactable(compliance.contactable()); changed = true; }
        if (!Objects.equals(m.getSuppressionReason(), compliance.suppressionReason())) { m.setSuppressionReason(compliance.suppressionReason()); changed = true; }
        if (!Objects.equals(m.getSnapshotDate(), rec.snapshotDate())) { m.setSnapshotDate(rec.snapshotDate()); changed = true; }
        if (!Objects.equals(m.getSourceSchemaVersion(), rec.schemaVersion())) { m.setSourceSchemaVersion(rec.schemaVersion()); changed = true; }
        if (!Objects.equals(m.getSourceUpdatedAt(), incomingUpdatedAt)) { m.setSourceUpdatedAt(incomingUpdatedAt); changed = true; }

        if (updateLastContactIfNewer(m, rec)) {
            changed = true;
        }
        return changed;
    }

    private boolean updateLastContactIfNewer(GoldenMember m, CanonicalMemberRecord rec) {
        if (rec.lastContactAt() == null) {
            return false;
        }
        if (m.getLastContactAt() == null || rec.lastContactAt().isAfter(m.getLastContactAt())) {
            m.setLastContactAt(rec.lastContactAt());
            m.setLastContactOutcome(rec.lastContactOutcome());
            m.setLastContactSource("EXPORT");
            return true;
        }
        return false;
    }

    private int saveRejects(String runId, List<RejectedRecord> rejects, Instant now) {
        for (RejectedRecord r : rejects) {
            IngestReject entity = new IngestReject();
            entity.setRunId(runId);
            entity.setTenantId(tenantId);
            entity.setSourceFile(r.sourceFile());
            entity.setRecordIndex(r.recordIndex());
            entity.setRecordType(r.recordType());
            entity.setMemberIdRef(r.memberIdRef());
            entity.setReason(r.reason());
            entity.setCreatedAt(now);
            rejectRepo.save(entity);
        }
        return rejects.size();
    }

    private int ingestClaims(List<CanonicalClaimRecord> claims, Instant now) {
        for (CanonicalClaimRecord c : claims) {
            boolean exists = claimRepo.existsByTenantIdAndMemberIdAndCodeAndServiceDateAndNote(
                    tenantId, c.memberId(), c.code(), c.serviceDate(), c.note());
            if (!exists) {
                RecentClaim rc = new RecentClaim();
                rc.setTenantId(tenantId);
                rc.setMemberId(c.memberId());
                rc.setCode(c.code());
                rc.setServiceDate(c.serviceDate());
                rc.setReceivedDate(c.receivedDate());
                rc.setNote(c.note());
                rc.setClosesGap(c.closesGap());
                rc.setIngestedAt(now);
                claimRepo.save(rc);
            }
        }
        return claims.size();
    }

    private Map<String, GapCodeSet> loadClosedGapIndex() {
        Map<String, GapCodeSet> map = new HashMap<>();
        for (RecentClaim rc : claimRepo.findByTenantIdAndClosesGapTrue(tenantId)) {
            GapCodeSet set = map.computeIfAbsent(rc.getMemberId(), k -> new GapCodeSet());
            set.codes.add(rc.getCode().toUpperCase(Locale.ROOT));
        }
        return map;
    }

    private void saveAudit(String memberId, String eventType, String details, Instant now) {
        MemberAuditEvent ev = new MemberAuditEvent();
        ev.setTenantId(tenantId);
        ev.setMemberId(memberId);
        ev.setEventType(eventType);
        ev.setDetails(details);
        ev.setCreatedAt(now);
        auditRepo.save(ev);
    }
}
