package com.northfork.ingest.adapter;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.northfork.ingest.service.IngestProperties;
import java.io.InputStream;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.stereotype.Component;

@Component
public class OrchardV2Adapter implements SourceExportAdapter {

    private static final Logger log = LoggerFactory.getLogger(OrchardV2Adapter.class);

    private final ObjectMapper objectMapper;
    private final IngestProperties properties;
    private final PathMatchingResourcePatternResolver resolver = new PathMatchingResourcePatternResolver();

    public OrchardV2Adapter(ObjectMapper objectMapper) {
        this(objectMapper, new IngestProperties());
    }

    @Autowired
    public OrchardV2Adapter(ObjectMapper objectMapper, IngestProperties properties) {
        this.objectMapper = objectMapper;
        this.properties = properties;
    }

    @Override
    public String version() {
        return "v2";
    }

    @Override
    public SourceBatch loadFromLocation(String dataDir) {
        String base = dataDir.endsWith("/") ? dataDir.substring(0, dataDir.length() - 1) : dataDir;
        List<CanonicalMemberRecord> members = new ArrayList<>();
        List<RejectedRecord> rejects = new ArrayList<>();

        try {
            Resource[] files = resolver.getResources(base + "/members_v2_*.json");
            Arrays.sort(files, Comparator.comparing(r -> r.getFilename() == null ? "" : r.getFilename()));
            for (Resource res : files) {
                parseV2File(res, members, rejects);
            }
        } catch (Exception ex) {
            rejects.add(new RejectedRecord("members_v2_*.json", -1, "MEMBER_FILE", null, "failed_to_read_v2_member_files"));
        }

        return new SourceBatch("v2", members, Collections.emptyList(), rejects);
    }

    private void parseV2File(Resource res, List<CanonicalMemberRecord> out, List<RejectedRecord> rejects) {
        String fileName = res.getFilename() != null ? res.getFilename() : "members_v2.json";
        try (InputStream is = res.getInputStream()) {
            JsonNode root = objectMapper.readTree(is);
            LocalDate snapshotDate = parseSnapshotDate(text(root, "exported_at"));
            JsonNode records = root.path("records");
            if (!records.isArray()) {
                rejects.add(new RejectedRecord(fileName, -1, "MEMBER_FILE", null, "missing_records_array"));
                return;
            }
            for (int i = 0; i < records.size(); i++) {
                JsonNode n = records.get(i);
                String rawRef = text(n, "member_ref");
                if (isBlank(rawRef)) {
                    rejects.add(new RejectedRecord(fileName, i, "MEMBER", null, "missing_member_ref"));
                    continue;
                }
                String memberId = rawRef.trim().toUpperCase(Locale.ROOT);

                String firstName = text(n, "first_name");
                String lastName = text(n, "last_name");
                if (isBlank(firstName) || isBlank(lastName)) {
                    rejects.add(new RejectedRecord(fileName, i, "MEMBER", memberId, "missing_name"));
                    continue;
                }

                Instant recordUpdatedAt = parseInstant(text(n, "record_updated_at"));
                if (recordUpdatedAt == null) {
                    rejects.add(new RejectedRecord(fileName, i, "MEMBER", memberId, "missing_or_invalid_record_updated_at"));
                    continue;
                }

                JsonNode consent = n.path("consent");
                String outreach = text(consent, "outreach");
                boolean prefPhone;
                boolean prefSms = false;
                boolean doNotContact;
                if ("opted_out".equalsIgnoreCase(outreach != null ? outreach.trim() : null)) {
                    prefPhone = false;
                    doNotContact = true;
                } else if ("allowed".equalsIgnoreCase(outreach != null ? outreach.trim() : null)) {
                    prefPhone = true;
                    doNotContact = false;
                } else {
                    rejects.add(new RejectedRecord(fileName, i, "MEMBER", memberId, "invalid_consent_outreach"));
                    continue;
                }

                String careManager = text(n, "care_manager");
                if (isBlank(careManager)) {
                    careManager = "Unassigned";
                }

                String riskTier = text(n, "risk_tier");
                String riskLevel = properties.mapRiskTier(riskTier);
                if (isBlank(riskLevel)) {
                    log.warn("v2_unknown_risk_tier file={} member_id={} risk_tier={} fallback=Low", fileName, memberId, riskTier);
                    riskLevel = "Low";
                }

                JsonNode contact = n.path("contact");
                String phoneRaw = text(contact, "phone");
                String language = text(contact, "language");

                List<String> openGaps = new ArrayList<>();
                JsonNode gapsNode = n.path("care_gaps");
                if (gapsNode.isArray()) {
                    for (JsonNode g : gapsNode) {
                        String measure = text(g, "measure");
                        String status = text(g, "status");
                        if (!isBlank(measure) && status != null && "open".equalsIgnoreCase(status.trim())) {
                            openGaps.add(measure.trim().toUpperCase(Locale.ROOT));
                        }
                    }
                }

                JsonNode lastContact = n.path("last_contact");
                Instant lastContactAt = parseInstant(text(lastContact, "at"));
                String lastContactOutcome = text(lastContact, "outcome");

                Integer birthYear = n.hasNonNull("birth_year") && n.get("birth_year").isInt()
                        ? n.get("birth_year").asInt() : null;

                out.add(new CanonicalMemberRecord(
                        fileName, i, snapshotDate, "v2",
                        memberId, firstName.trim(), lastName.trim(),
                        text(n, "sex"), birthYear, language,
                        phoneRaw, careManager.trim(), riskLevel.trim(),
                        openGaps, lastContactAt, lastContactOutcome,
                        prefPhone, prefSms, doNotContact,
                        parseDate(text(n, "date_of_death")),
                        recordUpdatedAt
                ));
            }
        } catch (Exception ex) {
            rejects.add(new RejectedRecord(fileName, -1, "MEMBER_FILE", null, "invalid_json"));
        }
    }

    private static String text(JsonNode node, String field) {
        if (node == null || node.isMissingNode() || node.isNull()) return null;
        JsonNode v = node.get(field);
        return (v == null || v.isNull()) ? null : v.asText();
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    private static LocalDate parseDate(String s) {
        if (isBlank(s)) return null;
        try { return LocalDate.parse(s.trim()); } catch (Exception ex) { return null; }
    }

    private static LocalDate parseSnapshotDate(String s) {
        if (isBlank(s)) return null;
        try { return OffsetDateTime.parse(s.trim()).toLocalDate(); } catch (Exception ex) {
            return parseDate(s);
        }
    }

    private static Instant parseInstant(String s) {
        if (isBlank(s)) return null;
        try {
            return OffsetDateTime.parse(s.trim()).toInstant();
        } catch (Exception ex) {
            try { return Instant.parse(s.trim()); } catch (Exception ignored) { return null; }
        }
    }
}
