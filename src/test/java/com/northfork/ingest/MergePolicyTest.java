package com.northfork.ingest;

import static org.junit.jupiter.api.Assertions.*;

import com.northfork.ingest.domain.GoldenMember;
import com.northfork.ingest.service.MergePolicy;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class MergePolicyTest {

    @Test
    void normalizesValidAndRejectsInvalidPhones() {
        assertEquals("+18045550183", MergePolicy.normalizePhone("(804) 555-0183").normalized());
        assertTrue(MergePolicy.normalizePhone("(804) 555-0183").valid());
        assertTrue(MergePolicy.normalizePhone("1-804-555-0183").valid());
        assertFalse(MergePolicy.normalizePhone("").valid());
        assertFalse(MergePolicy.normalizePhone("N/A").valid());
        assertFalse(MergePolicy.normalizePhone("(804) 555-01").valid());
        assertFalse(MergePolicy.normalizePhone("5550100").valid());
    }

    @Test
    void complianceOverrideRulesWork() {
        assertEquals("DECEASED",
                MergePolicy.evaluateCompliance(LocalDate.of(2026, 12, 2), false, true, true).suppressionReason());
        assertFalse(MergePolicy.evaluateCompliance(null, true, true, true).contactable());
        assertEquals("DO_NOT_CONTACT",
                MergePolicy.evaluateCompliance(null, true, true, false).suppressionReason());
        assertEquals("NO_CONSENTED_CHANNEL",
                MergePolicy.evaluateCompliance(null, false, false, false).suppressionReason());
        assertTrue(MergePolicy.evaluateCompliance(null, false, true, false).contactable());
    }

    @Test
    void priorityOrderingSortsRiskThenGapsThenStaleness() {
        GoldenMember low = member("M-1", 1, 3, null);
        GoldenMember highRecent = member("M-2", 3, 2, Instant.parse("2026-12-20T00:00:00Z"));
        GoldenMember highNever = member("M-3", 3, 2, null);
        GoldenMember veryHigh = member("M-4", 4, 1, Instant.parse("2026-12-25T00:00:00Z"));
        GoldenMember highThreeGaps = member("M-5", 3, 3, Instant.parse("2026-12-28T00:00:00Z"));

        List<GoldenMember> list = Arrays.asList(low, highRecent, highNever, veryHigh, highThreeGaps);
        list.sort(MergePolicy.priorityComparator());

        assertEquals("M-4", list.get(0).getMemberId());
        assertEquals("M-5", list.get(1).getMemberId());
        assertEquals("M-3", list.get(2).getMemberId());
        assertEquals("M-2", list.get(3).getMemberId());
        assertEquals("M-1", list.get(4).getMemberId());
    }

    private GoldenMember member(String id, int rank, int gaps, Instant lastContact) {
        GoldenMember m = new GoldenMember();
        m.setMemberId(id);
        m.setRiskRank(rank);
        m.setOpenGapsCount(gaps);
        m.setLastContactAt(lastContact);
        return m;
    }
}
