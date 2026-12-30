package com.northfork.ingest.web;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.northfork.ingest.domain.ContactOutcome;
import com.northfork.ingest.domain.IngestReject;
import com.northfork.ingest.domain.IngestRun;
import com.northfork.ingest.service.IngestService;
import com.northfork.ingest.service.MemberQueryService;
import com.northfork.ingest.service.OutcomeService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1")
public class MemberApiController {

    private final MemberQueryService queryService;
    private final OutcomeService outcomeService;
    private final IngestService ingestService;

    public record OutcomeRequest(
            @JsonAlias("member_id") @NotBlank String memberId,
            @NotBlank String outcome,
            String channel,
            @JsonAlias("care_manager") String careManager,
            String notes,
            @JsonAlias("contacted_at") Instant contactedAt,
            @JsonAlias("idempotency_key") String idempotencyKey
    ) {}

    public MemberApiController(
            MemberQueryService queryService,
            OutcomeService outcomeService,
            IngestService ingestService) {
        this.queryService = queryService;
        this.outcomeService = outcomeService;
        this.ingestService = ingestService;
    }

    @GetMapping("/summary")
    public MemberQueryService.SystemSummary summary() {
        return queryService.getSummary();
    }

    @GetMapping("/members")
    public List<MemberQueryService.MemberView> listMembers(
            @RequestParam(required = false) String careManager,
            @RequestParam(required = false) Boolean contactable,
            @RequestParam(required = false) String riskLevel,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "50") int size) {
        return queryService.listMembers(careManager, contactable, riskLevel, page, size);
    }

    @GetMapping("/members/prioritized")
    public List<MemberQueryService.MemberView> prioritized(
            @RequestParam(required = false) String careManager,
            @RequestParam(defaultValue = "false") boolean onlyReachable,
            @RequestParam(defaultValue = "100") int limit) {
        return queryService.getPrioritizedList(careManager, onlyReachable, limit);
    }

    @GetMapping("/members/suppressed")
    public List<MemberQueryService.MemberView> suppressed() {
        return queryService.getSuppressedMembers();
    }

    @GetMapping("/members/{memberId}")
    public MemberQueryService.MemberDetailView memberDetail(@PathVariable String memberId) {
        return queryService.getMemberDetail(memberId);
    }

    @GetMapping("/outcomes")
    public List<ContactOutcome> listOutcomes(@RequestParam(required = false) String memberId) {
        return queryService.listOutcomes(memberId);
    }

    @PostMapping("/outcomes")
    public ResponseEntity<?> logOutcome(
            @RequestHeader(value = "Idempotency-Key", required = false) String headerKey,
            @Valid @RequestBody OutcomeRequest req) {
        String key = (headerKey != null && !headerKey.isBlank()) ? headerKey : req.idempotencyKey();
        OutcomeService.OutcomeResult res = outcomeService.logOutcome(new OutcomeService.OutcomeCommand(
                req.memberId(), req.outcome(), req.channel(), req.careManager(),
                req.notes(), req.contactedAt(), key
        ));
        HttpStatus status = res.replayed() ? HttpStatus.OK : HttpStatus.CREATED;
        return ResponseEntity.status(status).body(Map.of(
                "replayed", res.replayed(),
                "outcome", res.outcome()
        ));
    }

    @PostMapping("/ingest")
    public ResponseEntity<?> triggerIngest(
            @RequestParam(defaultValue = "v1") String version,
            @RequestParam(required = false) String dataDir,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        try {
            IngestService.IngestResult res = ingestService.runIngest(version, dataDir, idempotencyKey);
            return ResponseEntity.ok(Map.of(
                    "replayed", res.replayed(),
                    "run", res.run()
            ));
        } catch (IngestService.VersionDisabledException ex) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of(
                    "error", "VERSION_DISABLED",
                    "version", version,
                    "message", ex.getMessage()
            ));
        }
    }

    @GetMapping("/ingest/runs")
    public List<IngestRun> listRuns() {
        return queryService.listRuns();
    }

    @GetMapping("/ingest/rejects")
    public List<IngestReject> listRejects() {
        return queryService.listRejects();
    }
}
