package com.northfork.ingest.web;

import java.time.Instant;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class HealthController {

    private final JdbcTemplate jdbcTemplate;

    public HealthController(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @GetMapping("/healthz")
    public Map<String, Object> healthz() {
        return Map.of(
                "status", "UP",
                "service", "northfork-member-ingest",
                "timestamp", Instant.now().toString()
        );
    }

    @GetMapping("/readyz")
    public ResponseEntity<?> readyz() {
        try {
            Integer ok = jdbcTemplate.queryForObject("SELECT 1", Integer.class);
            if (ok != null && ok == 1) {
                return ResponseEntity.ok(Map.of(
                        "status", "READY",
                        "database", "UP",
                        "timestamp", Instant.now().toString()
                ));
            }
        } catch (Exception ex) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of(
                    "status", "NOT_READY",
                    "database", "DOWN",
                    "timestamp", Instant.now().toString()
            ));
        }
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of(
                "status", "NOT_READY",
                "database", "UNKNOWN",
                "timestamp", Instant.now().toString()
        ));
    }
}
