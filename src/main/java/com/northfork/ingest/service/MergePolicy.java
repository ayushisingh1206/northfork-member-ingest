package com.northfork.ingest.service;

import com.northfork.ingest.domain.GoldenMember;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

public final class MergePolicy {

    private MergePolicy() {}

    public record PhoneResult(String normalized, boolean valid) {}
    public record ComplianceResult(boolean contactable, String suppressionReason) {}

    public static int riskRank(String riskLevel) {
        if (riskLevel == null) return 0;
        return switch (riskLevel.trim().toLowerCase()) {
            case "very high" -> 4;
            case "high" -> 3;
            case "moderate" -> 2;
            case "low" -> 1;
            default -> 0;
        };
    }

    public static PhoneResult normalizePhone(String raw) {
        if (raw == null || raw.isBlank()) {
            return new PhoneResult(null, false);
        }
        StringBuilder digits = new StringBuilder();
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (Character.isDigit(c)) {
                digits.append(c);
            }
        }
        String d = digits.toString();
        if (d.length() == 11 && d.startsWith("1")) {
            d = d.substring(1);
        }
        if (d.length() == 10) {
            return new PhoneResult("+1" + d, true);
        }
        return new PhoneResult(null, false);
    }

    public static ComplianceResult evaluateCompliance(LocalDate deceasedDate, boolean doNotContact, boolean prefPhone, boolean prefSms) {
        if (deceasedDate != null) {
            return new ComplianceResult(false, "DECEASED");
        }
        if (doNotContact) {
            return new ComplianceResult(false, "DO_NOT_CONTACT");
        }
        if (!prefPhone && !prefSms) {
            return new ComplianceResult(false, "NO_CONSENTED_CHANNEL");
        }
        return new ComplianceResult(true, null);
    }

    public static List<String> parseGapCsv(String csv) {
        if (csv == null || csv.isBlank()) {
            return Collections.emptyList();
        }
        List<String> out = new ArrayList<>();
        for (String part : csv.split(",")) {
            if (!part.isBlank()) {
                out.add(part.trim());
            }
        }
        return out;
    }

    public static String toGapCsv(List<String> codes) {
        if (codes == null || codes.isEmpty()) return "";
        Set<String> sorted = new TreeSet<>();
        for (String c : codes) {
            if (c != null && !c.isBlank()) {
                sorted.add(c.trim().toUpperCase());
            }
        }
        return String.join(",", sorted);
    }

    public static int priorityScore(GoldenMember m, Instant referenceTime) {
        int base = m.getRiskRank() * 100 + m.getOpenGapsCount() * 20;
        if (m.getLastContactAt() == null) {
            return base + 30;
        }
        long days = Math.max(0, ChronoUnit.DAYS.between(m.getLastContactAt(), referenceTime));
        int staleness = (int) Math.min(29, days / 3);
        return base + staleness;
    }

    public static Comparator<GoldenMember> priorityComparator() {
        return Comparator
                .comparingInt(GoldenMember::getRiskRank).reversed()
                .thenComparing(Comparator.comparingInt(GoldenMember::getOpenGapsCount).reversed())
                .thenComparing(GoldenMember::getLastContactAt, Comparator.nullsFirst(Comparator.naturalOrder()))
                .thenComparing(GoldenMember::getMemberId);
    }

    public static boolean isReachable(GoldenMember m) {
        return m.isContactable()
                && m.isPhoneValid()
                && !"wrong_number".equalsIgnoreCase(m.getLastContactOutcome());
    }

    public static List<String> validOutcomes() {
        return Arrays.asList("reached", "voicemail", "no_answer", "wrong_number", "callback_requested", "declined");
    }
}
