package com.northfork.ingest.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "app.auto-ingest-on-startup", havingValue = "true")
public class StartupIngestRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(StartupIngestRunner.class);
    private final IngestService ingestService;

    public StartupIngestRunner(IngestService ingestService) {
        this.ingestService = ingestService;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (ingestService.isVersionEnabled("v1")) {
            log.info("startup_ingest_trigger key=startup-v1-seed");
            ingestService.runIngest("v1", null, "startup-v1-seed");
        } else {
            log.warn("startup_ingest_skipped version=v1 reason=version_disabled");
        }
        if (ingestService.isVersionEnabled("v2")) {
            log.info("startup_ingest_trigger key=startup-v2-overlap");
            ingestService.runIngest("v2", null, "startup-v2-overlap");
        } else {
            log.warn("startup_ingest_skipped version=v2 reason=version_disabled");
        }
    }
}
