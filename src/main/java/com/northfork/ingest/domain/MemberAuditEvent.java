package com.northfork.ingest.domain;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "member_audit_events")
public class MemberAuditEvent {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "tenant_id", nullable = false, length = 64) private String tenantId;
    @Column(name = "member_id", nullable = false, length = 64) private String memberId;
    @Column(name = "event_type", nullable = false, length = 64) private String eventType;
    @Column(name = "details", nullable = false, length = 256) private String details;
    @Column(name = "created_at", nullable = false) private Instant createdAt;

    public Long getId() { return id; }
    public String getTenantId() { return tenantId; }
    public void setTenantId(String v) { this.tenantId = v; }
    public String getMemberId() { return memberId; }
    public void setMemberId(String v) { this.memberId = v; }
    public String getEventType() { return eventType; }
    public void setEventType(String v) { this.eventType = v; }
    public String getDetails() { return details; }
    public void setDetails(String v) { this.details = v; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant v) { this.createdAt = v; }
}
