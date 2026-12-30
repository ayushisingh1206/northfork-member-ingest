package com.northfork.ingest.adapter;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.northfork.ingest.service.IngestProperties;
import java.io.InputStream;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.stereotype.Component;

@Component
public class OrchardV1Adapter implements SourceExportAdapter {

    private final ObjectMapper objectMapper;
    private final IngestProperties properties;
    private final PathMatchingResourcePatternResolver resolver = new PathMatchingResourcePatternResolver();

    public OrchardV1Adapter(ObjectMapper objectMapper) {
        this(objectMapper, new IngestProperties());
    }

    @Autowired
    public OrchardV1Adapter(ObjectMapper objectMapper, IngestProperties properties) {
        this.objectMapper = objectMapper;
        this.properties = properties;
    }

    @Override
    public String version() {
        return "v1";
    }

    @Override
    public SourceBatch loadFromLocation(String dataDir) {
        String base = dataDir.endsWith("/") ? dataDir.substring(0, dataDir.length() - 1) : dataDir;
        List<CanonicalMemberRecord> members = new ArrayList<>();
        List<CanonicalClaimRecord> claims = new ArrayList<>();
        List<RejectedRecord> rejects = new ArrayList<>();

        try {
            Resource[] memberFiles = resolver.getResources(base + "/members_page_*.json");
            Arrays.sort(memberFiles, Comparator.comparing(r -> r.getFilename() == null ? "" : r.getFilename()));
            for (Resource res : memberFiles) {
                parseMemberFile(res, members, rejects);
            }
        } catch (Exception ex) {
            rejects.add(new RejectedRecord("members_page_*.json", -1, "MEMBER_FILE", null, "failed_to_read_member_files"));
        }

        try {
            Resource claimRes = resolver.getResource(base + "/recent_claims.json");
            if (claimRes.exists()) {
                parseClaimFile(claimRes, claims, rejects);
            }
        } catch (Exception ex) {
            rejects.add(new RejectedRecord("recent_claims.json", -1, "CLAIM_FILE", null, "failed_to_read_claims_file"));
        }

        return new SourceBatch("v1", members, claims, rejects);
    }

    private void parseMemberFile(Resource res, List<CanonicalMemberRecord> out, List<RejectedRecord> rejects) {
        String fileName = res.getFilename() != null ? res.getFilename() : "members.json";
        Instant v1UpdatedAt = properties.v1BaselineInstant();
        try (InputStream is = res.getInputStream()) {
            JsonNode root = objectMapper.readTree(is);
            LocalDate snapshotDate = parseDate(text(root, "snapshot_date"));
            JsonNode data = root.path("data");
            if (!data.isArray()) {
                rejects.add(new RejectedRecord(fileName, -1, "MEMBER_FILE", null, "missing_data_array"));
                return;
            }
            for (int i = 0; i < data.size(); i++) {
                JsonNode n = data.get(i);
                String memberId = text(n, "member_id");
                String firstName = text(n, "first_name");
                String lastName = text(n, "last_name");
                String careManager = text(n, "care_manager");
                String riskLevel = text(n, "risk_level");

                if (isBlank(memberId)) {
                    rejects.add(new RejectedRecord(fileName, i, "MEMBER", null, "missing_member_id"));
                    continue;
                }
                String normalizedId = memberId.trim().toUpperCase(Locale.ROOT);
                if (isBlank(firstName) || isBlank(lastName)) {
                    rejects.add(new RejectedRecord(fileName, i, "MEMBER", normalizedId, "missing_name"));
                    continue;
                }
                if (isBlank(careManager)) {
                    careManager = "Unassigned";
                }
                if (isBlank(riskLevel)) {
                    riskLevel = "Low";
                }

                List<String> gaps = new ArrayList<>();
                JsonNode gapsNode = n.path("open_gaps");
                if (gapsNode.isArray()) {
                    for (JsonNode g : gapsNode) {
                        if (g.isTextual() && !g.asText().isBlank()) {
                            gaps.add(g.asText().trim().toUpperCase(Locale.ROOT));
                        }
                    }
                }

                JsonNode prefs = n.path("contact_prefs");
                boolean prefPhone = prefs.path("phone").asBoolean(false);
                boolean prefSms = prefs.path("sms").asBoolean(false);
                boolean doNotContact = prefs.path("do_not_contact").asBoolean(false);

                Integer birthYear = n.hasNonNull("birth_year") && n.get("birth_year").isInt()
                        ? n.get("birth_year").asInt() : null;

                out.add(new CanonicalMemberRecord(
                        fileName, i, snapshotDate, "v1",
                        normalizedId, firstName.trim(), lastName.trim(),
                        text(n, "sex"), birthYear, text(n, "preferred_language"),
                        text(n, "phone"), careManager.trim(), riskLevel.trim(),
                        gaps, parseInstant(text(n, "last_contact_at")),
                        text(n, "last_contact_outcome"),
                        prefPhone, prefSms, doNotContact,
                        parseDate(text(n, "deceased_date")),
                        v1UpdatedAt
                ));
            }
        } catch (Exception ex) {
            rejects.add(new RejectedRecord(fileName, -1, "MEMBER_FILE", null, "invalid_json"));
        }
    }

    private void parseClaimFile(Resource res, List<CanonicalClaimRecord> out, List<RejectedRecord> rejects) {
        String fileName = res.getFilename() != null ? res.getFilename() : "recent_claims.json";
        try (InputStream is = res.getInputStream()) {
            JsonNode root = objectMapper.readTree(is);
            JsonNode data = root.path("data");
            if (!data.isArray()) {
                rejects.add(new RejectedRecord(fileName, -1, "CLAIM_FILE", null, "missing_data_array"));
                return;
            }
            for (int i = 0; i < data.size(); i++) {
                JsonNode n = data.get(i);
                String memberId = text(n, "member_id");
                String code = text(n, "code");
                LocalDate serviceDate = parseDate(text(n, "service_date"));
                LocalDate receivedDate = parseDate(text(n, "received_date"));
                String note = text(n, "note");
                if (isBlank(memberId) || isBlank(code) || serviceDate == null) {
                    rejects.add(new RejectedRecord(fileName, i, "CLAIM", memberId, "missing_required_claim_fields"));
                    continue;
                }
                String cleanNote = isBlank(note) ? "informational" : note.trim();
                boolean closesGap = "closes_gap".equalsIgnoreCase(cleanNote);
                out.add(new CanonicalClaimRecord(
                        fileName, i, memberId.trim().toUpperCase(Locale.ROOT), code.trim().toUpperCase(Locale.ROOT),
                        serviceDate, receivedDate, cleanNote, closesGap
                ));
            }
        } catch (Exception ex) {
            rejects.add(new RejectedRecord(fileName, -1, "CLAIM_FILE", null, "invalid_json"));
        }
    }

    private static String text(JsonNode node, String field) {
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

    private static Instant parseInstant(String s) {
        if (isBlank(s)) return null;
        try { return Instant.parse(s.trim()); } catch (Exception ex) { return null; }
    }
}
