package com.northfork.ingest;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = {
        "app.tenant-id=northfork-flag-test",
        "app.auto-ingest-on-startup=false",
        "app.v1-ingest-enabled=false"
})
class VersionFlagIntegrationTest {

    @Autowired private MockMvc mockMvc;

    @Test
    void disabledV1ReturnsConflict() throws Exception {
        mockMvc.perform(post("/v1/ingest")
                        .param("version", "v1")
                        .header("Idempotency-Key", "flag-off-v1-1"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("VERSION_DISABLED"));
    }
}
