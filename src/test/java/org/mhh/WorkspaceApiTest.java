package org.mhh;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:workspaces")
@AutoConfigureMockMvc
class WorkspaceApiTest {
    static final String ROOT = "/api/v1/workspaces", KEY = "X-Workspace-Key";
    @Autowired MockMvc api;
    @Autowired ObjectMapper json;

    String newWorkspace() throws Exception {
        return json.readTree(api.perform(post(ROOT)).andExpect(status().isCreated())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andReturn().getResponse().getContentAsString()).get("workspaceKey").asText();
    }

    private String createStandalone(String alias) throws Exception {
        String body = json.writeValueAsString(java.util.Map.of("alias", alias,
                "originalUrl", "https://example.org/" + alias));
        return api.perform(post("/api/v1/urls").contentType("application/json").content(body))
                .andExpect(status().isCreated()).andReturn().getResponse().getHeader("X-Management-Token");
    }

    @Test void membershipRequiresBothSecretsAndCannotStealLinks() throws Exception {
        String key = newWorkspace(), other = newWorkspace(), token = createStandalone("manual");
        String directory = ROOT + "/me/links", path = directory + "/@manual";
        String owner = "X-Management-Token";
        api.perform(put(path).header(KEY, key)).andExpect(status().isForbidden());
        api.perform(put(path).header(owner, token)).andExpect(status().isForbidden());
        for (int attempt = 0; attempt < 2; attempt++) {
            api.perform(put(path).header(KEY, key).header(owner, token)).andExpect(status().isNoContent());
        }
        api.perform(delete(path).header(KEY, key).header(owner, "bad")).andExpect(status().isForbidden());
        api.perform(delete(path).header(KEY, other).header(owner, token)).andExpect(status().isNoContent());
        api.perform(put(path).header(KEY, other).header(owner, token)).andExpect(status().isConflict());
        api.perform(get(directory).header(KEY, key)).andExpect(jsonPath("$[0].shortCode").value("@manual"));
        for (int attempt = 0; attempt < 2; attempt++) {
            api.perform(delete(path).header(KEY, key).header(owner, token)).andExpect(status().isNoContent());
        }
        api.perform(get(directory).header(KEY, key)).andExpect(content().json("[]", true));
        api.perform(get("/@manual")).andExpect(redirectedUrl("https://example.org/manual"));
        api.perform(put(path).header(KEY, other).header(owner, token)).andExpect(status().isNoContent());
    }

    @Test void directoryIsPrivateAndIndependentOfLinkLifetime() throws Exception {
        String key = newWorkspace(), other = newWorkspace();
        String directory = ROOT + "/me/links";
        String body = "{\"alias\":\"catalog\",\"originalUrl\":\"https://example.org/catalog\"}";
        api.perform(post("/api/v1/urls").header(KEY, "invalid").contentType("application/json").content(body))
                .andExpect(status().isForbidden());
        String token = api.perform(post("/api/v1/urls").header(KEY, key).contentType("application/json").content(body))
                .andExpect(status().isCreated()).andReturn().getResponse().getHeader("X-Management-Token");
        api.perform(get(directory)).andExpect(status().isForbidden());
        api.perform(get(directory).header(KEY, other)).andExpect(content().json("[]", true));
        String page = api.perform(get(directory).header(KEY, key)).andExpect(jsonPath("$[0].shortCode").value("@catalog"))
                .andReturn().getResponse().getContentAsString();
        api.perform(get(directory).header(KEY, key).param("beforeId", json.readTree(page).get(0).get("id").asText()))
                .andExpect(content().json("[]", true));
        String rotated = json.readTree(api.perform(post(ROOT + "/me/key").header(KEY, key)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString()).get("workspaceKey").asText();
        api.perform(get(directory).header(KEY, key)).andExpect(status().isForbidden());
        api.perform(delete(ROOT + "/me").header(KEY, rotated)).andExpect(status().isNoContent());
        api.perform(get(directory).header(KEY, rotated)).andExpect(status().isForbidden());
        api.perform(get("/@catalog")).andExpect(redirectedUrl("https://example.org/catalog"));
        api.perform(delete("/api/v1/urls/@catalog").header("X-Management-Token", token)).andExpect(status().isNoContent());
    }
}
