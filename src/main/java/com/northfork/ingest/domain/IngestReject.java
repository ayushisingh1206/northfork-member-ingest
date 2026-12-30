package com.northfork.ingest.domain;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "ingest_rejects")
public class IngestReject {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "run_id", nullable = false, length = 64) private String runId;
    @Column(name = "tenant_id", nullable = false, length = 64) private String tenantId;
    @Column(name = "source_file", nullable = false, length = 128) private String sourceFile;
    @Column(name = "record_index", nullable = false) private int recordIndex;
    @Column(name = "record_type", nullable = false, length = 32) private String recordType;
    @Column(name = "member_id_ref", length = 64) private String memberIdRef;
    @Column(name = "reason", nullable = false, length = 256) private String reason;
    @Column(name = "created_at", nullable = false) private Instant createdAt;

    public Long getId() { return id; }
    public String getRunId() { return runId; }
    public void setRunId(String v) { this.runId = v; }
    public String getTenantId() { return tenantId; }
    public void setTenantId(String v) { this.tenantId = v; }
    public String getSourceFile() { return sourceFile; }
    public void setSourceFile(String v) { this.sourceFile = v; }
    public int getRecordIndex() { return recordIndex; }
    public void setRecordIndex(int v) { this.recordIndex = v; }
    public String getRecordType() { return recordType; }
    public void setRecordType(String v) { this.recordType = v; }
    public String getMemberIdRef() { return memberIdRef; }
    public void setMemberIdRef(String v) { this.memberIdRef = v; }
    public String getReason() { return reason; }
    public void setReason(String v) { this.reason = v; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant v) { this.createdAt = v; }
}
