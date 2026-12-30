package com.northfork.ingest.adapter;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record CanonicalMemberRecord(
        String sourceFile,
        int recordIndex,
        LocalDate snapshotDate,
        String schemaVersion,
        String memberId,
        String firstName,
        String lastName,
        String sex,
        Integer birthYear,
        String preferredLanguage,
        String phoneRaw,
        String careManager,
        String riskLevel,
        List<String> openGaps,
        Instant lastContactAt,
        String lastContactOutcome,
        boolean prefPhone,
        boolean prefSms,
        boolean doNotContact,
        LocalDate deceasedDate,
        Instant sourceUpdatedAt
) {
    public CanonicalMemberRecord(
            String sourceFile,
            int recordIndex,
            LocalDate snapshotDate,
            String schemaVersion,
            String memberId,
            String firstName,
            String lastName,
            String sex,
            Integer birthYear,
            String preferredLanguage,
            String phoneRaw,
            String careManager,
            String riskLevel,
            List<String> openGaps,
            Instant lastContactAt,
            String lastContactOutcome,
            boolean prefPhone,
            boolean prefSms,
            boolean doNotContact,
            LocalDate deceasedDate) {
        this(sourceFile, recordIndex, snapshotDate, schemaVersion, memberId, firstName, lastName,
                sex, birthYear, preferredLanguage, phoneRaw, careManager, riskLevel, openGaps,
                lastContactAt, lastContactOutcome, prefPhone, prefSms, doNotContact, deceasedDate, null);
    }
}
