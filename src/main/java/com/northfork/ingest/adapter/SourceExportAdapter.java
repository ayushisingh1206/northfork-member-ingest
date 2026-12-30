package com.northfork.ingest.adapter;

public interface SourceExportAdapter {
    String version();
    SourceBatch loadFromLocation(String dataDir);
}
