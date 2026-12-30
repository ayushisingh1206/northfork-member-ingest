package com.northfork.ingest.adapter;

import java.util.List;

public record SourceBatch(
        String schemaVersion,
        List<CanonicalMemberRecord> members,
        List<CanonicalClaimRecord> claims,
        List<RejectedRecord> rejects
) {}
