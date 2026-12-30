package com.northfork.ingest.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "recent_claims")
public class RecentClaim {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "tenant_id", nullable = false, length = 64) private String tenantId;
    @Column(name = "member_id", nullable = false, length = 64) private String memberId;
    @Column(name = "code", nullable = false, length = 64) private String code;
    @Column(name = "service_date", nullable = false) private LocalDate serviceDate;
    @Column(name = "received_date") private LocalDate receivedDate;
    @Column(name = "note", nullable = false, length = 64) private String note;
    @Column(name = "closes_gap", nullable = false) private boolean closesGap;
    @Column(name = "ingested_at", nullable = false) private Instant ingestedAt;

    public Long getId() { return id; }
    public String getTenantId() { return tenantId; }
    public void setTenantId(String v) { this.tenantId = v; }
    public String getMemberId() { return memberId; }
    public void setMemberId(String v) { this.memberId = v; }
    public String getCode() { return code; }
    public void setCode(String v) { this.code = v; }
    public LocalDate getServiceDate() { return serviceDate; }
    public void setServiceDate(LocalDate v) { this.serviceDate = v; }
    public LocalDate getReceivedDate() { return receivedDate; }
    public void setReceivedDate(LocalDate v) { this.receivedDate = v; }
    public String getNote() { return note; }
    public void setNote(String v) { this.note = v; }
    public boolean isClosesGap() { return closesGap; }
    public void setClosesGap(boolean v) { this.closesGap = v; }
    public Instant getIngestedAt() { return ingestedAt; }
    public void setIngestedAt(Instant v) { this.ingestedAt = v; }
}
