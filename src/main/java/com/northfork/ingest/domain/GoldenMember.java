package com.northfork.ingest.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "golden_members")
public class GoldenMember {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "tenant_id", nullable = false, length = 64) private String tenantId;
    @Column(name = "member_id", nullable = false, length = 64) private String memberId;
    @Column(name = "first_name", nullable = false, length = 128) private String firstName;
    @Column(name = "last_name", nullable = false, length = 128) private String lastName;
    @Column(name = "sex", length = 16) private String sex;
    @Column(name = "birth_year") private Integer birthYear;
    @Column(name = "preferred_language", length = 16) private String preferredLanguage;
    @Column(name = "phone_raw", length = 64) private String phoneRaw;
    @Column(name = "phone_normalized", length = 32) private String phoneNormalized;
    @Column(name = "phone_valid", nullable = false) private boolean phoneValid;
    @Column(name = "care_manager", nullable = false, length = 128) private String careManager;
    @Column(name = "risk_level", nullable = false, length = 32) private String riskLevel;
    @Column(name = "risk_rank", nullable = false) private int riskRank;
    @Column(name = "source_open_gaps", nullable = false, length = 512) private String sourceOpenGaps = "";
    @Column(name = "closed_gaps", nullable = false, length = 512) private String closedGaps = "";
    @Column(name = "open_gaps", nullable = false, length = 512) private String openGaps = "";
    @Column(name = "open_gaps_count", nullable = false) private int openGapsCount;
    @Column(name = "last_contact_at") private Instant lastContactAt;
    @Column(name = "last_contact_outcome", length = 64) private String lastContactOutcome;
    @Column(name = "last_contact_source", nullable = false, length = 32) private String lastContactSource = "EXPORT";
    @Column(name = "pref_phone", nullable = false) private boolean prefPhone;
    @Column(name = "pref_sms", nullable = false) private boolean prefSms;
    @Column(name = "do_not_contact", nullable = false) private boolean doNotContact;
    @Column(name = "deceased_date") private LocalDate deceasedDate;
    @Column(name = "contactable", nullable = false) private boolean contactable;
    @Column(name = "suppression_reason", length = 64) private String suppressionReason;
    @Column(name = "snapshot_date") private LocalDate snapshotDate;
    @Column(name = "source_schema_version", nullable = false, length = 16) private String sourceSchemaVersion = "v1";
    @Column(name = "source_updated_at") private Instant sourceUpdatedAt;
    @Column(name = "created_at", nullable = false) private Instant createdAt;
    @Column(name = "updated_at", nullable = false) private Instant updatedAt;

    public Long getId() { return id; }
    public String getTenantId() { return tenantId; }
    public void setTenantId(String v) { this.tenantId = v; }
    public String getMemberId() { return memberId; }
    public void setMemberId(String v) { this.memberId = v; }
    public String getFirstName() { return firstName; }
    public void setFirstName(String v) { this.firstName = v; }
    public String getLastName() { return lastName; }
    public void setLastName(String v) { this.lastName = v; }
    public String getSex() { return sex; }
    public void setSex(String v) { this.sex = v; }
    public Integer getBirthYear() { return birthYear; }
    public void setBirthYear(Integer v) { this.birthYear = v; }
    public String getPreferredLanguage() { return preferredLanguage; }
    public void setPreferredLanguage(String v) { this.preferredLanguage = v; }
    public String getPhoneRaw() { return phoneRaw; }
    public void setPhoneRaw(String v) { this.phoneRaw = v; }
    public String getPhoneNormalized() { return phoneNormalized; }
    public void setPhoneNormalized(String v) { this.phoneNormalized = v; }
    public boolean isPhoneValid() { return phoneValid; }
    public void setPhoneValid(boolean v) { this.phoneValid = v; }
    public String getCareManager() { return careManager; }
    public void setCareManager(String v) { this.careManager = v; }
    public String getRiskLevel() { return riskLevel; }
    public void setRiskLevel(String v) { this.riskLevel = v; }
    public int getRiskRank() { return riskRank; }
    public void setRiskRank(int v) { this.riskRank = v; }
    public String getSourceOpenGaps() { return sourceOpenGaps; }
    public void setSourceOpenGaps(String v) { this.sourceOpenGaps = v; }
    public String getClosedGaps() { return closedGaps; }
    public void setClosedGaps(String v) { this.closedGaps = v; }
    public String getOpenGaps() { return openGaps; }
    public void setOpenGaps(String v) { this.openGaps = v; }
    public int getOpenGapsCount() { return openGapsCount; }
    public void setOpenGapsCount(int v) { this.openGapsCount = v; }
    public Instant getLastContactAt() { return lastContactAt; }
    public void setLastContactAt(Instant v) { this.lastContactAt = v; }
    public String getLastContactOutcome() { return lastContactOutcome; }
    public void setLastContactOutcome(String v) { this.lastContactOutcome = v; }
    public String getLastContactSource() { return lastContactSource; }
    public void setLastContactSource(String v) { this.lastContactSource = v; }
    public boolean isPrefPhone() { return prefPhone; }
    public void setPrefPhone(boolean v) { this.prefPhone = v; }
    public boolean isPrefSms() { return prefSms; }
    public void setPrefSms(boolean v) { this.prefSms = v; }
    public boolean isDoNotContact() { return doNotContact; }
    public void setDoNotContact(boolean v) { this.doNotContact = v; }
    public LocalDate getDeceasedDate() { return deceasedDate; }
    public void setDeceasedDate(LocalDate v) { this.deceasedDate = v; }
    public boolean isContactable() { return contactable; }
    public void setContactable(boolean v) { this.contactable = v; }
    public String getSuppressionReason() { return suppressionReason; }
    public void setSuppressionReason(String v) { this.suppressionReason = v; }
    public LocalDate getSnapshotDate() { return snapshotDate; }
    public void setSnapshotDate(LocalDate v) { this.snapshotDate = v; }
    public String getSourceSchemaVersion() { return sourceSchemaVersion; }
    public void setSourceSchemaVersion(String v) { this.sourceSchemaVersion = v; }
    public Instant getSourceUpdatedAt() { return sourceUpdatedAt; }
    public void setSourceUpdatedAt(Instant v) { this.sourceUpdatedAt = v; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant v) { this.createdAt = v; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant v) { this.updatedAt = v; }
}
