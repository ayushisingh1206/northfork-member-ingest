package com.northfork.ingest.domain;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "ingest_runs")
public class IngestRun {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "run_id", nullable = false, unique = true, length = 64) private String runId;
    @Column(name = "tenant_id", nullable = false, length = 64) private String tenantId;
    @Column(name = "idempotency_key", length = 128) private String idempotencyKey;
    @Column(name = "source_version", nullable = false, length = 16) private String sourceVersion;
    @Column(name = "status", nullable = false, length = 32) private String status;
    @Column(name = "members_read", nullable = false) private int membersRead;
    @Column(name = "members_inserted", nullable = false) private int membersInserted;
    @Column(name = "members_updated", nullable = false) private int membersUpdated;
    @Column(name = "members_unchanged", nullable = false) private int membersUnchanged;
    @Column(name = "claims_read", nullable = false) private int claimsRead;
    @Column(name = "gaps_closed", nullable = false) private int gapsClosed;
    @Column(name = "records_rejected", nullable = false) private int recordsRejected;
    @Column(name = "started_at", nullable = false) private Instant startedAt;
    @Column(name = "completed_at") private Instant completedAt;
    @Column(name = "error_code", length = 128) private String errorCode;

    public Long getId() { return id; }
    public String getRunId() { return runId; }
    public void setRunId(String v) { this.runId = v; }
    public String getTenantId() { return tenantId; }
    public void setTenantId(String v) { this.tenantId = v; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public void setIdempotencyKey(String v) { this.idempotencyKey = v; }
    public String getSourceVersion() { return sourceVersion; }
    public void setSourceVersion(String v) { this.sourceVersion = v; }
    public String getStatus() { return status; }
    public void setStatus(String v) { this.status = v; }
    public int getMembersRead() { return membersRead; }
    public void setMembersRead(int v) { this.membersRead = v; }
    public int getMembersInserted() { return membersInserted; }
    public void setMembersInserted(int v) { this.membersInserted = v; }
    public int getMembersUpdated() { return membersUpdated; }
    public void setMembersUpdated(int v) { this.membersUpdated = v; }
    public int getMembersUnchanged() { return membersUnchanged; }
    public void setMembersUnchanged(int v) { this.membersUnchanged = v; }
    public int getClaimsRead() { return claimsRead; }
    public void setClaimsRead(int v) { this.claimsRead = v; }
    public int getGapsClosed() { return gapsClosed; }
    public void setGapsClosed(int v) { this.gapsClosed = v; }
    public int getRecordsRejected() { return recordsRejected; }
    public void setRecordsRejected(int v) { this.recordsRejected = v; }
    public Instant getStartedAt() { return startedAt; }
    public void setStartedAt(Instant v) { this.startedAt = v; }
    public Instant getCompletedAt() { return completedAt; }
    public void setCompletedAt(Instant v) { this.completedAt = v; }
    public String getErrorCode() { return errorCode; }
    public void setErrorCode(String v) { this.errorCode = v; }
}
