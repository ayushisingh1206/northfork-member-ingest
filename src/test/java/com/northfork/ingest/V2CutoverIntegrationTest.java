package com.northfork.ingest;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.northfork.ingest.domain.GoldenMember;
import com.northfork.ingest.repo.GoldenMemberRepository;
import com.northfork.ingest.service.IngestService;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = {
        "app.tenant-id=northfork-v2-test",
        "app.auto-ingest-on-startup=false"
})
class V2CutoverIntegrationTest {

    private static final String TENANT = "northfork-v2-test";

    @Autowired private MockMvc mockMvc;
    @Autowired private IngestService ingestService;
    @Autowired private GoldenMemberRepository memberRepo;

    @TempDir Path tempDir;

    @Test
    void v2OverlapPrecedenceNormalizationAndStickyCompliance() throws Exception {
        IngestService.IngestResult v1 = ingestService.runIngest("v1", null, "v2it-seed-v1");
        assertEquals(112, v1.run().getMembersInserted());

        IngestService.IngestResult v2 = ingestService.runIngest("v2", null, "v2it-seed-v2");
        assertFalse(v2.replayed());
        assertEquals(4, v2.run().getMembersRead());
        assertEquals(0, v2.run().getMembersInserted());
        assertEquals(3, v2.run().getMembersUpdated());
        assertEquals(1, v2.run().getMembersUnchanged());
        assertEquals(0, v2.run().getRecordsRejected());

        // Idempotency key replay
        IngestService.IngestResult v2Replay = ingestService.runIngest("v2", null, "v2it-seed-v2");
        assertTrue(v2Replay.replayed());

        // Record-level idempotency with fresh key
        IngestService.IngestResult v2Rerun = ingestService.runIngest("v2", null, "v2it-seed-v2-rerun");
        assertEquals(0, v2Rerun.run().getMembersUpdated());
        assertEquals(4, v2Rerun.run().getMembersUnchanged());

        // 1. Trimmed/uppercased ID, closed BCS-E dropped, prior last_contact preserved
        GoldenMember marcus = memberRepo.findByTenantIdAndMemberId(TENANT, "SYN-M-071709").orElseThrow();
        assertEquals("Marcus", marcus.getFirstName());
        assertEquals("Bell", marcus.getLastName());
        assertEquals("High", marcus.getRiskLevel());
        assertEquals(3, marcus.getRiskRank());
        assertEquals("GSD", marcus.getOpenGaps());
        assertTrue(marcus.isContactable());
        assertEquals("v2", marcus.getSourceSchemaVersion());
        assertEquals(Instant.parse("2026-12-25T11:30:00Z"), marcus.getSourceUpdatedAt());
        assertEquals("voicemail", marcus.getLastContactOutcome());

        // 2. Opt-out becomes sticky DNC and blocks outreach with 409
        GoldenMember rosa = memberRepo.findByTenantIdAndMemberId(TENANT, "SYN-M-040059").orElseThrow();
        assertEquals("Rosa", rosa.getFirstName());
        assertEquals("Very High", rosa.getRiskLevel());
        assertEquals(4, rosa.getRiskRank());
        assertEquals("EED,GSD", rosa.getOpenGaps());
        assertTrue(rosa.isDoNotContact());
        assertFalse(rosa.isContactable());
        assertEquals("DO_NOT_CONTACT", rosa.getSuppressionReason());
        assertEquals("v2", rosa.getSourceSchemaVersion());

        mockMvc.perform(post("/v1/outcomes")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Idempotency-Key", "v2it-rosa-blocked")
                        .content("{\"member_id\":\"SYN-M-040059\",\"outcome\":\"voicemail\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("COMPLIANCE_CONFLICT"));

        // 3. Ivy updated to Moderate with newer last_contact
        GoldenMember ivy = memberRepo.findByTenantIdAndMemberId(TENANT, "SYN-M-593356").orElseThrow();
        assertEquals("Ivy", ivy.getFirstName());
        assertEquals("Moderate", ivy.getRiskLevel());
        assertEquals(2, ivy.getRiskRank());
        assertEquals("EED", ivy.getOpenGaps());
        assertEquals("reached", ivy.getLastContactOutcome());
        assertTrue(ivy.isContactable());

        // 4. Stale v2 record (2026-11-01) does not overwrite v1 (2026-12-20) deceased member
        GoldenMember vernon = memberRepo.findByTenantIdAndMemberId(TENANT, "SYN-M-970288").orElseThrow();
        assertEquals("Vernon", vernon.getFirstName());
        assertEquals(LocalDate.of(2026, 12, 2), vernon.getDeceasedDate());
        assertFalse(vernon.isContactable());
        assertEquals("DECEASED", vernon.getSuppressionReason());
        assertEquals("v1", vernon.getSourceSchemaVersion());

        // Summary counts: 112 total (no duplicate), 98 contactable, 14 suppressed (3 deceased, 11 DNC)
        mockMvc.perform(get("/v1/summary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalMembers").value(112))
                .andExpect(jsonPath("$.contactableMembers").value(98))
                .andExpect(jsonPath("$.suppressedMembers").value(14))
                .andExpect(jsonPath("$.deceasedCount").value(3))
                .andExpect(jsonPath("$.doNotContactCount").value(11));

        // 5. Even a newer permissive v2 record cannot clear deceased_date
        String newerPermissive = """
                {"schema_version":"2.0","exported_at":"2026-12-26T12:00:00-06:00","records":[
                  {"member_ref":"SYN-M-970288","first_name":"Vernon","last_name":"Kimura","sex":"F","birth_year":1976,
                   "care_manager":"Brooks T.","risk_tier":"tier_4",
                   "contact":{"phone":"804-555-0155","language":"en"},
                   "care_gaps":[{"measure":"GSD","status":"open"}],
                   "consent":{"outreach":"allowed"},
                   "date_of_death":null,
                   "last_contact":{"at":null,"outcome":null},
                   "record_updated_at":"2026-12-26T18:00:00Z"}
                ]}
                """;
        Files.writeString(tempDir.resolve("members_v2_sticky.json"), newerPermissive);
        ingestService.runIngest("v2", "file:" + tempDir.toAbsolutePath(), "v2it-sticky-newer");

        GoldenMember stillDeceased = memberRepo.findByTenantIdAndMemberId(TENANT, "SYN-M-970288").orElseThrow();
        assertEquals(LocalDate.of(2026, 12, 2), stillDeceased.getDeceasedDate());
        assertFalse(stillDeceased.isContactable());
        assertEquals("DECEASED", stillDeceased.getSuppressionReason());

        mockMvc.perform(post("/v1/outcomes")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Idempotency-Key", "v2it-vernon-blocked")
                        .content("{\"member_id\":\"SYN-M-970288\",\"outcome\":\"voicemail\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("COMPLIANCE_CONFLICT"));
    }
}
