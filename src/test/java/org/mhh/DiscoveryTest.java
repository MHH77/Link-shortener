package org.mhh;

import org.junit.jupiter.api.Test;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class DiscoveryTest extends AccountFixture {
    @Test void catalogAndGuestCreation() throws Exception {
        api.perform(get("/api/v1/features")).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.key=='maxClicks' && @.registeredOnly==true)]").isNotEmpty())
                .andExpect(jsonPath("$[?(@.key=='originalUrl' && @.registeredOnly==false)]").isNotEmpty());
        send(body(post("/api/v1/urls"), java.util.Map.of("originalUrl", "https://example.org/%0d%0A")),400);
        var created = send(body(post("/api/v1/urls"), java.util.Map.of("originalUrl", "https://example.org/catalog-test")),201);
        var link = read(created);
        send(body(patch("/api/v1/urls/" + link.get("shortCode").asText())
                .header("X-Management-Token",created.getHeader("X-Management-Token")),
                java.util.Map.of("originalUrl","https://example.org/changed")),403);
        api.perform(get("/" + link.get("shortCode").asText())).andExpect(redirectedUrl("https://example.org/catalog-test"));
    }
}
