package com.northfork.ingest.adapter;

import java.time.LocalDate;

public record CanonicalClaimRecord(
        String sourceFile,
        int recordIndex,
        String memberId,
        String code,
        LocalDate serviceDate,
        LocalDate receivedDate,
        String note,
        boolean closesGap
) {}
