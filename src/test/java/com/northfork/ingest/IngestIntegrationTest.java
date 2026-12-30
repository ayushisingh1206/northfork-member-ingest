package com.northfork.ingest;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.northfork.ingest.service.IngestService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class IngestIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private IngestService ingestService;
    @Autowired private ObjectMapper mapper;

    @Test
    void fullIngestIdempotencyComplianceAndOutcomeFlow() throws Exception {
        IngestService.IngestResult first = ingestService.runIngest("v1", null, "it-seed-1");
        assertFalse(first.replayed());
        assertEquals(112, first.run().getMembersRead());
        assertEquals(112, first.run().getMembersInserted());
        assertEquals(8, first.run().getClaimsRead());
        assertEquals(0, first.run().getRecordsRejected());

        // Same idempotency key replays without re-running
        IngestService.IngestResult replay = ingestService.runIngest("v1", null, "it-seed-1");
        assertTrue(replay.replayed());
        assertEquals(first.run().getRunId(), replay.run().getRunId());

        // New key on same data updates nothing (record-level idempotency)
        IngestService.IngestResult reingest = ingestService.runIngest("v1", null, "it-seed-2");
        assertFalse(reingest.replayed());
        assertEquals(0, reingest.run().getMembersInserted());
        assertEquals(0, reingest.run().getMembersUpdated());
        assertEquals(112, reingest.run().getMembersUnchanged());

        // Summary reflects audited data counts
        mockMvc.perform(get("/v1/summary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalMembers").value(112))
                .andExpect(jsonPath("$.contactableMembers").value(99))
                .andExpect(jsonPath("$.suppressedMembers").value(13))
                .andExpect(jsonPath("$.deceasedCount").value(3))
                .andExpect(jsonPath("$.doNotContactCount").value(10))
                .andExpect(jsonPath("$.invalidPhoneCount").value(4))
                .andExpect(jsonPath("$.totalClaims").value(8));

        // Prioritized list excludes all suppressed and zero-gap members
        MvcResult priRes = mockMvc.perform(get("/v1/members/prioritized"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode priList = mapper.readTree(priRes.getResponse().getContentAsString());
        assertTrue(priList.size() > 0 && priList.size() <= 99);
        for (JsonNode m : priList) {
            assertTrue(m.path("contactable").asBoolean());
            assertFalse(m.path("doNotContact").asBoolean());
            assertTrue(m.path("deceasedDate").isNull());
            assertTrue(m.path("openGapsCount").asInt() > 0);
        }

        // Outcomes blocked with 409 for deceased and DNC members
        String deceasedBody = "{\"member_id\":\"SYN-M-970288\",\"outcome\":\"voicemail\"}";
        mockMvc.perform(post("/v1/outcomes")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Idempotency-Key", "blocked-dec-1")
                        .content(deceasedBody))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("COMPLIANCE_CONFLICT"));

        String dncBody = "{\"member_id\":\"SYN-M-245132\",\"outcome\":\"reached\"}";
        mockMvc.perform(post("/v1/outcomes")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Idempotency-Key", "blocked-dnc-1")
                        .content(dncBody))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("COMPLIANCE_CONFLICT"));

        // Valid outcome creates (201) then idempotently replays (200)
        String okBody = "{\"member_id\":\"SYN-M-487456\",\"outcome\":\"reached\",\"channel\":\"phone\",\"notes\":\"Scheduled AWV\"}";
        mockMvc.perform(post("/v1/outcomes")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Idempotency-Key", "ok-out-1")
                        .content(okBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.replayed").value(false))
                .andExpect(jsonPath("$.outcome.outcome").value("reached"));

        mockMvc.perform(post("/v1/outcomes")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Idempotency-Key", "ok-out-1")
                        .content(okBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.replayed").value(true));

        // Member detail reflects API-sourced outcome
        mockMvc.perform(get("/v1/members/SYN-M-487456"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.member.lastContactOutcome").value("reached"))
                .andExpect(jsonPath("$.member.lastContactSource").value("API"))
                .andExpect(jsonPath("$.outcomes", hasSize(1)));

        // Admin HTML view loads cleanly
        mockMvc.perform(get("/admin"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Northfork Health Partners ACO")))
                .andExpect(content().string(containsString("112")));
    }
}
