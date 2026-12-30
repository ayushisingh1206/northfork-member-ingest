package com.northfork.ingest.service;

import java.time.Instant;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "app")
public class IngestProperties {

    private boolean v1IngestEnabled = true;
    private boolean v2IngestEnabled = true;
    private String v1BaselineUpdatedAt = "2026-12-20T00:00:00Z";
    private Map<String, String> v2RiskTierMap = defaultTierMap();

    private static Map<String, String> defaultTierMap() {
        Map<String, String> m = new HashMap<>();
        m.put("tier_4", "Very High");
        m.put("tier_3", "High");
        m.put("tier_2", "Moderate");
        m.put("tier_1", "Low");
        return m;
    }

    public boolean isV1IngestEnabled() { return v1IngestEnabled; }
    public void setV1IngestEnabled(boolean v1IngestEnabled) { this.v1IngestEnabled = v1IngestEnabled; }

    public boolean isV2IngestEnabled() { return v2IngestEnabled; }
    public void setV2IngestEnabled(boolean v2IngestEnabled) { this.v2IngestEnabled = v2IngestEnabled; }

    public String getV1BaselineUpdatedAt() { return v1BaselineUpdatedAt; }
    public void setV1BaselineUpdatedAt(String v1BaselineUpdatedAt) { this.v1BaselineUpdatedAt = v1BaselineUpdatedAt; }

    public Map<String, String> getV2RiskTierMap() { return v2RiskTierMap; }
    public void setV2RiskTierMap(Map<String, String> v2RiskTierMap) { this.v2RiskTierMap = v2RiskTierMap; }

    public Instant v1BaselineInstant() {
        return Instant.parse(v1BaselineUpdatedAt.trim());
    }

    public String mapRiskTier(String tier) {
        if (tier == null || tier.isBlank() || v2RiskTierMap == null) {
            return null;
        }
        String key = tier.trim().toLowerCase(Locale.ROOT);
        for (Map.Entry<String, String> e : v2RiskTierMap.entrySet()) {
            if (e.getKey() != null && e.getKey().trim().toLowerCase(Locale.ROOT).equals(key)) {
                return e.getValue();
            }
        }
        return null;
    }
}
