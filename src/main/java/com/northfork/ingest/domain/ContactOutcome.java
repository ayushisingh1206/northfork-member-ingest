package com.northfork.ingest.domain;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "contact_outcomes")
public class ContactOutcome {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "tenant_id", nullable = false, length = 64) private String tenantId;
    @Column(name = "member_id", nullable = false, length = 64) private String memberId;
    @Column(name = "idempotency_key", nullable = false, length = 128) private String idempotencyKey;
    @Column(name = "outcome", nullable = false, length = 64) private String outcome;
    @Column(name = "channel", nullable = false, length = 32) private String channel = "phone";
    @Column(name = "care_manager", length = 128) private String careManager;
    @Column(name = "notes", length = 500) private String notes;
    @Column(name = "contacted_at", nullable = false) private Instant contactedAt;
    @Column(name = "created_at", nullable = false) private Instant createdAt;

    public Long getId() { return id; }
    public String getTenantId() { return tenantId; }
    public void setTenantId(String v) { this.tenantId = v; }
    public String getMemberId() { return memberId; }
    public void setMemberId(String v) { this.memberId = v; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public void setIdempotencyKey(String v) { this.idempotencyKey = v; }
    public String getOutcome() { return outcome; }
    public void setOutcome(String v) { this.outcome = v; }
    public String getChannel() { return channel; }
    public void setChannel(String v) { this.channel = v; }
    public String getCareManager() { return careManager; }
    public void setCareManager(String v) { this.careManager = v; }
    public String getNotes() { return notes; }
    public void setNotes(String v) { this.notes = v; }
    public Instant getContactedAt() { return contactedAt; }
    public void setContactedAt(Instant v) { this.contactedAt = v; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant v) { this.createdAt = v; }
}
