package com.northfork.ingest.adapter;

public record RejectedRecord(
        String sourceFile,
        int recordIndex,
        String recordType,
        String memberIdRef,
        String reason
) {}
