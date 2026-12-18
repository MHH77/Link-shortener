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

    private static final String ACCESS = ROOT + "/me/analytics-key";

    private String issueReader(String owner) throws Exception {
        return json.readTree(api.perform(post(ACCESS).header(KEY, owner)).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andReturn().getResponse().getContentAsString()).get("analyticsKey").asText();
    }

    @Test void analyticsAccessIsReadOnlyAndRevocable() throws Exception {
        String owner = newWorkspace();
        var today = java.time.LocalDate.now(java.time.ZoneOffset.UTC);
        String report = ROOT + "/me/analytics/report?from=" + today + "&to=" + today;
        api.perform(get(ACCESS).header(KEY, owner)).andExpect(jsonPath("$.enabled").value(false));
        String reader = issueReader(owner);
        api.perform(get(ACCESS).header(KEY, owner)).andExpect(content().json("{\"enabled\":true}", true));
        api.perform(get(report).header(KEY, reader)).andExpect(status().isOk());
        api.perform(get(ROOT + "/me/links").header(KEY, reader)).andExpect(status().isForbidden());
        api.perform(post(ACCESS).header(KEY, reader)).andExpect(status().isForbidden());
        api.perform(delete(ROOT + "/me").header(KEY, reader)).andExpect(status().isForbidden());
        String next = issueReader(owner);
        api.perform(get(report).header(KEY, reader)).andExpect(status().isForbidden());
        api.perform(get(report).header(KEY, next)).andExpect(status().isOk());
        api.perform(delete(ACCESS).header(KEY, owner)).andExpect(status().isNoContent());
        api.perform(delete(ACCESS).header(KEY, owner)).andExpect(status().isNoContent());
        api.perform(get(report).header(KEY, next)).andExpect(status().isForbidden());
        String last = issueReader(owner);
        api.perform(post(ROOT + "/me/key").header(KEY, owner)).andExpect(status().isOk());
        api.perform(get(report).header(KEY, last)).andExpect(status().isForbidden());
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

    @Test void ranksOnlyVisitedMembersAndBreaksTiesByCode() throws Exception {
        String owner = newWorkspace(), reader = issueReader(owner), other = newWorkspace();
        var today = java.time.LocalDate.now(java.time.ZoneOffset.UTC);
        String path = ROOT + "/me/analytics/top-links";
        String range = path + "?from=" + today + "&to=" + today;
        api.perform(get(range)).andExpect(status().isForbidden());
        api.perform(get(range).header(KEY, reader)).andExpect(content().json("[]", true));
        for (int limit : new int[]{0, 51}) {
            api.perform(get(range).header(KEY, owner).param("limit", Integer.toString(limit)))
                    .andExpect(status().isBadRequest());
        }
        api.perform(get(path).header(KEY, reader).param("from", today.minusDays(30).toString())
                .param("to", today.toString())).andExpect(status().isBadRequest());
        for (String alias : java.util.List.of("zulu", "beta", "alpha", "quiet", "foreign")) {
            String token = createStandalone(alias);
            api.perform(put(ROOT + "/me/links/@" + alias).header(KEY, alias.equals("foreign") ? other : owner)
                    .header("X-Management-Token", token)).andExpect(status().isNoContent());
            if (!alias.equals("quiet")) api.perform(get("/@" + alias)).andExpect(status().isFound());
        }
        api.perform(get("/@zulu")).andExpect(status().isFound());
        api.perform(get(range).header(KEY, reader)).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(content().json("""
                        [{"shortCode":"@zulu","clicks":2},{"shortCode":"@alpha","clicks":1},
                         {"shortCode":"@beta","clicks":1}]
                        """, true));
        api.perform(get(range).header(KEY, owner).param("limit", "1"))
                .andExpect(content().json("[{\"shortCode\":\"@zulu\",\"clicks\":2}]", true));
        String yesterday = today.minusDays(1).toString();
        api.perform(get(path).header(KEY, reader).param("from", yesterday).param("to", yesterday))
                .andExpect(content().json("[]", true));
    }

    @Test void reportAggregatesOnlyCurrentMembersAcrossUtcDays() throws Exception {
        String key = newWorkspace(), other = newWorkspace();
        String report = ROOT + "/me/analytics/report";
        var today = java.time.LocalDate.now(java.time.ZoneOffset.UTC);
        String range = "?from=" + today.minusDays(1) + "&to=" + today;
        api.perform(get(report + range)).andExpect(status().isForbidden());
        api.perform(get(report + "?from=" + today.minusDays(30) + "&to=" + today).header(KEY, key))
                .andExpect(status().isBadRequest());
        String token = null;
        for (String alias : java.util.List.of("outside", "first", "second")) {
            token = createStandalone(alias);
            api.perform(get("/@" + alias)).andExpect(status().isFound());
            api.perform(put(ROOT + "/me/links/@" + alias).header(KEY, alias.equals("outside") ? other : key)
                    .header("X-Management-Token", token)).andExpect(status().isNoContent());
        }
        api.perform(get(report + range).header(KEY, key)).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.totalClicks").value(2))
                .andExpect(jsonPath("$.days[0].clicks").value(0))
                .andExpect(jsonPath("$.days[1].clicks").value(2));
        api.perform(delete(ROOT + "/me/links/@second").header(KEY, key).header("X-Management-Token", token))
                .andExpect(status().isNoContent());
        api.perform(get(report + range).header(KEY, key)).andExpect(jsonPath("$.totalClicks").value(1));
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
