package com.northfork.ingest.service;

import com.northfork.ingest.domain.ContactOutcome;
import com.northfork.ingest.domain.GoldenMember;
import com.northfork.ingest.domain.MemberAuditEvent;
import com.northfork.ingest.repo.ContactOutcomeRepository;
import com.northfork.ingest.repo.GoldenMemberRepository;
import com.northfork.ingest.repo.MemberAuditEventRepository;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OutcomeService {

    private static final Logger log = LoggerFactory.getLogger(OutcomeService.class);

    private final GoldenMemberRepository memberRepo;
    private final ContactOutcomeRepository outcomeRepo;
    private final MemberAuditEventRepository auditRepo;
    private final String tenantId;

    public record OutcomeCommand(
            String memberId,
            String outcome,
            String channel,
            String careManager,
            String notes,
            Instant contactedAt,
            String idempotencyKey
    ) {}

    public record OutcomeResult(ContactOutcome outcome, boolean replayed) {}

    public OutcomeService(
            GoldenMemberRepository memberRepo,
            ContactOutcomeRepository outcomeRepo,
            MemberAuditEventRepository auditRepo,
            @Value("${app.tenant-id:northfork-aco}") String tenantId) {
        this.memberRepo = memberRepo;
        this.outcomeRepo = outcomeRepo;
        this.auditRepo = auditRepo;
        this.tenantId = tenantId;
    }

    @Transactional
    public OutcomeResult logOutcome(OutcomeCommand cmd) {
        if (cmd.memberId() == null || cmd.memberId().isBlank()) {
            throw new ApiExceptions.BadRequestException("member_id is required");
        }
        String memberId = cmd.memberId().trim();
        String outcomeValue = cmd.outcome() == null ? "" : cmd.outcome().trim().toLowerCase();
        if (!MergePolicy.validOutcomes().contains(outcomeValue)) {
            throw new ApiExceptions.BadRequestException("Invalid outcome. Allowed: " + String.join(", ", MergePolicy.validOutcomes()));
        }

        String channel = (cmd.channel() == null || cmd.channel().isBlank()) ? "phone" : cmd.channel().trim().toLowerCase();
        if (!channel.equals("phone") && !channel.equals("sms")) {
            throw new ApiExceptions.BadRequestException("Invalid channel. Allowed: phone, sms");
        }

        String key = (cmd.idempotencyKey() == null || cmd.idempotencyKey().isBlank())
                ? "auto-" + UUID.randomUUID()
                : cmd.idempotencyKey().trim();

        GoldenMember member = memberRepo.findByTenantIdAndMemberIdForUpdate(tenantId, memberId)
                .orElseThrow(() -> new ApiExceptions.NotFoundException("Member not found: " + memberId));

        Optional<ContactOutcome> existing = outcomeRepo.findByTenantIdAndIdempotencyKey(tenantId, key);
        if (existing.isPresent()) {
            log.info("outcome_replayed tenant={} member_id={} idempotency_key={}", tenantId, memberId, key);
            return new OutcomeResult(existing.get(), true);
        }

        if (!member.isContactable()) {
            log.warn("outcome_blocked_compliance tenant={} member_id={} reason={}",
                    tenantId, memberId, member.getSuppressionReason());
            throw new ApiExceptions.ConflictException(
                    "Member is suppressed and must not be contacted: " + member.getSuppressionReason());
        }

        Instant now = Instant.now();
        Instant contactedAt = cmd.contactedAt() != null ? cmd.contactedAt() : now;
        String notes = cmd.notes() == null ? null : cmd.notes().trim();
        if (notes != null && notes.length() > 500) {
            notes = notes.substring(0, 500);
        }
        String careMgr = (cmd.careManager() == null || cmd.careManager().isBlank())
                ? member.getCareManager() : cmd.careManager().trim();

        ContactOutcome entity = new ContactOutcome();
        entity.setTenantId(tenantId);
        entity.setMemberId(memberId);
        entity.setIdempotencyKey(key);
        entity.setOutcome(outcomeValue);
        entity.setChannel(channel);
        entity.setCareManager(careMgr);
        entity.setNotes(notes);
        entity.setContactedAt(contactedAt);
        entity.setCreatedAt(now);
        ContactOutcome saved = outcomeRepo.save(entity);

        if (member.getLastContactAt() == null || !contactedAt.isBefore(member.getLastContactAt())) {
            member.setLastContactAt(contactedAt);
            member.setLastContactOutcome(outcomeValue);
            member.setLastContactSource("API");
            member.setUpdatedAt(now);
            memberRepo.save(member);
        }

        MemberAuditEvent ev = new MemberAuditEvent();
        ev.setTenantId(tenantId);
        ev.setMemberId(memberId);
        ev.setEventType("OUTCOME_LOGGED");
        ev.setDetails("outcome=" + outcomeValue + ",channel=" + channel + ",key=" + key);
        ev.setCreatedAt(now);
        auditRepo.save(ev);

        log.info("outcome_logged tenant={} member_id={} outcome={} channel={} key={}",
                tenantId, memberId, outcomeValue, channel, key);
        return new OutcomeResult(saved, false);
    }
}
