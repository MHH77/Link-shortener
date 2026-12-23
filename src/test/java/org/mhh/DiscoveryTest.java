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
        var link = read(send(body(post("/api/v1/urls"), java.util.Map.of("originalUrl", "https://example.org/catalog-test")),201));
        api.perform(get("/" + link.get("shortCode").asText())).andExpect(redirectedUrl("https://example.org/catalog-test"));
    }
}
