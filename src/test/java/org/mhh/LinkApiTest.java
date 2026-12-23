package org.mhh;

import org.junit.jupiter.api.Test;
import org.mhh.domain.Url;
import org.mhh.repository.UrlRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import java.time.ZonedDateTime;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {"spring.datasource.url=jdbc:h2:mem:link-api",
        "app.legacy-token-edits=true", "app.moderation-token=test-moderator"})
@AutoConfigureMockMvc
class LinkApiTest {
    @Autowired MockMvc api;
    @Autowired UrlRepository links;
    @Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;
    @Autowired org.mhh.service.LinkAnalytics analytics;
    private static final String ROOT = "/api/v1/urls";
    private static final String TOKEN = "X-Management-Token";

    @Test void reportIncludesEmptyDaysAndRejectsUnavailableDates() throws Exception {
        var today = java.time.LocalDate.now(java.time.ZoneOffset.UTC);
        String token = api.perform(post(ROOT).contentType(MediaType.APPLICATION_JSON)
                .content("{\"originalUrl\":\"https://example.org/report-range\",\"alias\":\"range\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getHeader(TOKEN);
        String report = ROOT + "/@range/analytics/report";
        api.perform(head("/@range")).andExpect(status().isFound());
        api.perform(get("/@range")).andExpect(status().isFound());
        api.perform(get(report).param("from", today.minusDays(1).toString()).param("to", today.toString()))
                .andExpect(status().isForbidden());
        api.perform(get(report).header(TOKEN, token).param("from", today.minusDays(1).toString()).param("to", today.toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalClicks").value(1))
                .andExpect(jsonPath("$.days[0].day").value(today.minusDays(1).toString()))
                .andExpect(jsonPath("$.days[0].clicks").value(0)).andExpect(jsonPath("$.days[1].clicks").value(1));
        api.perform(get(report).header(TOKEN, token).param("from", today.minusDays(30).toString()).param("to", today.toString()))
                .andExpect(status().isBadRequest());
    }

    @Test void cannotCreateOrEditLinksBackToThePublicOrigin() throws Exception {
        String path = "/@cycle";
        String loop = "{\"originalUrl\":\"http://LOCALHOST.:7070/@cycle?from=test#jump\",\"alias\":\"cycle\"}";
        api.perform(post(ROOT).contentType(MediaType.APPLICATION_JSON).content(loop))
                .andExpect(status().isBadRequest());
        String token = api.perform(post(ROOT).contentType(MediaType.APPLICATION_JSON)
                .content("{\"originalUrl\":\"http://localhost:8080/page\",\"alias\":\"cycle\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getHeader(TOKEN);
        api.perform(patch(ROOT + path).header(TOKEN, token).contentType(MediaType.APPLICATION_JSON)
                .content("{\"originalUrl\":\"http://localhost:7070/@cycle\"}")).andExpect(status().isBadRequest());
        api.perform(head(path)).andExpect(redirectedUrl("http://localhost:8080/page"));
    }

    @Test void duplicateCreationDoesNotDiscloseTheExistingLink() throws Exception {
        String destination = "https://example.org/duplicate-private";
        api.perform(post(ROOT).contentType(MediaType.APPLICATION_JSON)
                .content("{\"originalUrl\":\"" + destination + "\",\"alias\":\"private-alias\"}"))
                .andExpect(status().isCreated());
        api.perform(post(ROOT).contentType(MediaType.APPLICATION_JSON)
                .content("{\"originalUrl\":\"" + destination + "\"}"))
                .andExpect(status().isConflict())
                .andExpect(header().doesNotExist(TOKEN))
                .andExpect(jsonPath("$.message").value("That destination or alias is already in use."));
    }

    @Test void unicodeDestinationsProduceAnAsciiLocationWithoutDoubleEncoding() throws Exception {
        String destination = "https://example.org/東京?q=one%20two#旅";
        String location = "https://example.org/%E6%9D%B1%E4%BA%AC?q=one%20two#%E6%97%85";
        api.perform(post(ROOT).contentType(MediaType.APPLICATION_JSON)
                .content("{\"originalUrl\":\"" + destination + "\",\"alias\":\"unicode\"}"))
                .andExpect(status().isCreated());
        api.perform(head("/@unicode")).andExpect(status().isFound()).andExpect(header().string("Location", location));
        api.perform(get("/@unicode")).andExpect(status().isFound()).andExpect(header().string("Location", location));
        api.perform(get(ROOT + "/@unicode")).andExpect(jsonPath("$.clickCount").value(1));
    }

    @Test void browserContractAllowsOnlyConfiguredOrigin() throws Exception {
        String origin = "http://localhost:4200";
        String review = "/api/v1/moderation/links/@review";
        api.perform(options(review).header("Origin", origin).header("Access-Control-Request-Method", "PUT")
                .header("Access-Control-Request-Headers", "X-Moderator-Token"))
                .andExpect(status().isOk()).andExpect(header().string("Access-Control-Allow-Origin", origin));
        api.perform(options(review).header("Origin", "https://unconfigured.example")
                .header("Access-Control-Request-Method", "PUT")).andExpect(status().isForbidden());
        api.perform(get(ROOT + "/unknown").header("Origin", origin)).andExpect(status().isNotFound())
                .andExpect(header().string("Access-Control-Expose-Headers", "X-Management-Token, Retry-After"));
    }

    @Test void moderatorCanDisableAndRestoreReportedLink() throws Exception {
        String path = "/api/v1/moderation/links/@review";
        String queue = "/api/v1/moderation/reports";
        String header = "X-Moderator-Token";
        api.perform(post(ROOT).contentType(MediaType.APPLICATION_JSON)
                .content("{\"originalUrl\":\"https://example.org/review\",\"alias\":\"review\"}"))
                .andExpect(status().isCreated());
        for (int repeat = 0; repeat < 2; repeat++)
            api.perform(post(ROOT + "/@review/reports")).andExpect(status().isAccepted());
        api.perform(get(queue)).andExpect(status().isForbidden());
        api.perform(get(path)).andExpect(status().isForbidden());
        api.perform(get(path).header(header, "test-moderator")).andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("REPORTED"))
                .andExpect(jsonPath("$.originalUrl").value("https://example.org/review"))
                .andExpect(jsonPath("$.clickCount").value(0));
        api.perform(get(queue).header(header, "test-moderator")).andExpect(content().json("[\"@review\"]", true));
        api.perform(put(path).param("disabled", "true")).andExpect(status().isForbidden());
        api.perform(get("/@review")).andExpect(status().isFound());
        api.perform(put(path).header(header, "test-moderator").param("disabled", "true")).andExpect(status().isNoContent());
        api.perform(get("/@review")).andExpect(status().isGone())
                .andExpect(header().string("Cache-Control", "no-store"));
        api.perform(head("/@review")).andExpect(status().isGone())
                .andExpect(header().string("Cache-Control", "no-store"));
        api.perform(get(path).header(header, "test-moderator")).andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("DISABLED")).andExpect(jsonPath("$.clickCount").value(1));
        api.perform(get(ROOT + "/@review")).andExpect(jsonPath("$.clickCount").value(1));
        api.perform(get(queue).header(header, "test-moderator")).andExpect(content().json("[]", true));
        api.perform(put(path).header(header, "test-moderator").param("disabled", "false")).andExpect(status().isNoContent());
        api.perform(get("/@review")).andExpect(status().isFound());
    }

    @Test void conditionalReviewChecksTheDestinationBeforeRecordingADecision() throws Exception {
        String original = "https://example.org/before-review";
        String updated = "https://example.org/after-review";
        String token = api.perform(post(ROOT).contentType(MediaType.APPLICATION_JSON)
                .content("{\"originalUrl\":\"" + original + "\",\"alias\":\"changed\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getHeader(TOKEN);
        api.perform(patch(ROOT + "/@changed").header(TOKEN, token).contentType(MediaType.APPLICATION_JSON)
                .content("{\"originalUrl\":\"" + updated + "\"}")).andExpect(status().isOk());
        String review = "/api/v1/moderation/links/@changed";
        api.perform(put(review).header("X-Moderator-Token", "test-moderator").param("disabled", "true")
                .contentType(MediaType.APPLICATION_JSON).content("{\"expectedDestination\":\"" + original + "\"}"))
                .andExpect(status().isConflict());
        api.perform(head("/@changed")).andExpect(status().isFound());
        long id = links.findByShortCode("@changed").orElseThrow().getId();
        org.junit.jupiter.api.Assertions.assertEquals(0, jdbc.queryForObject(
                "select count(*) from moderation_decision where link_id=?", Integer.class, id));
        api.perform(put(review).header("X-Moderator-Token", "test-moderator").param("disabled", "true")
                .contentType(MediaType.APPLICATION_JSON).content("{\"expectedDestination\":\"" + updated + "\"}"))
                .andExpect(status().isNoContent());
        api.perform(head("/@changed")).andExpect(status().isGone());
    }

    @Test void decisionsRemainReviewableAfterOwnerDeletion() throws Exception {
        String history = "/api/v1/moderation/decisions";
        String header = "X-Moderator-Token";
        String token = api.perform(post(ROOT).contentType(MediaType.APPLICATION_JSON)
                .content("{\"originalUrl\":\"https://example.org/audit\",\"alias\":\"audit\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getHeader(TOKEN);
        long linkId = links.findByShortCode("@audit").orElseThrow().getId();
        for (String disabled : new String[]{"true", "false"}) {
            api.perform(put("/api/v1/moderation/links/@audit").header(header, "test-moderator")
                    .param("disabled", disabled)).andExpect(status().isNoContent());
        }
        api.perform(delete(ROOT + "/@audit").header(TOKEN, token)).andExpect(status().isNoContent());
        api.perform(get(history).header(TOKEN, token)).andExpect(status().isForbidden());
        api.perform(get(history).header(header, "test-moderator").param("beforeId", "0")).andExpect(status().isBadRequest());
        long newest = jdbc.queryForObject("select max(id) from moderation_decision where link_id=?", Long.class, linkId);
        api.perform(get(history).header(header, "test-moderator")).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(newest)).andExpect(jsonPath("$[0].nextState").value("ACTIVE"));
        api.perform(get(history).header(header, "test-moderator").param("beforeId", Long.toString(newest)))
                .andExpect(jsonPath("$[0].linkId").value(linkId)).andExpect(jsonPath("$[0].nextState").value("DISABLED"));
    }

    @Test void analyticsRequireOwnershipAndExpireOldBuckets() throws Exception {
        String token = api.perform(post(ROOT).contentType(MediaType.APPLICATION_JSON)
                .content("{\"originalUrl\":\"https://example.org/stats\",\"alias\":\"stats\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getHeader(TOKEN);
        long id = links.findByShortCode("@stats").orElseThrow().getId();
        jdbc.update("insert into daily_click values (?, DATE '2000-01-01', 10)", id);
        api.perform(get("/@stats")).andExpect(status().isFound());
        api.perform(head("/@stats")).andExpect(status().isFound());
        String stats = ROOT + "/@stats/analytics";
        api.perform(get(stats)).andExpect(status().isForbidden());
        api.perform(get(stats).header(TOKEN, token)).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].clicks").value(1));
        analytics.purge();
        org.junit.jupiter.api.Assertions.assertEquals(1, jdbc.queryForObject(
                "select count(*) from daily_click where link_id = ?", Integer.class, id));
        api.perform(delete(ROOT + "/@stats").header(TOKEN, token)).andExpect(status().isNoContent());
        org.junit.jupiter.api.Assertions.assertEquals(0, jdbc.queryForObject(
                "select count(*) from daily_click where link_id = ?", Integer.class, id));
    }

    @Test void rotatingOwnerTokenRevokesPreviousAccess() throws Exception {
        String link = ROOT + "/@rotate";
        String token = api.perform(post(ROOT).contentType(MediaType.APPLICATION_JSON)
                .content("{\"originalUrl\":\"https://example.org/rotate\",\"alias\":\"rotate\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getHeader(TOKEN);
        String rotation = link + "/management-token";
        api.perform(post(rotation)).andExpect(status().isForbidden());
        String replacement = api.perform(post(rotation).header(TOKEN, token)).andExpect(status().isNoContent())
                .andExpect(header().string("Cache-Control", "no-store")).andExpect(header().exists(TOKEN))
                .andReturn().getResponse().getHeader(TOKEN);
        api.perform(post(rotation).header(TOKEN, token)).andExpect(status().isForbidden());
        api.perform(delete(link).header(TOKEN, token)).andExpect(status().isForbidden());
        api.perform(get(link + "/analytics").header(TOKEN, replacement)).andExpect(status().isOk());
        api.perform(head("/@rotate")).andExpect(redirectedUrl("https://example.org/rotate"));
    }

    @Test void ownerUpdatesDestinationAndExpiry() throws Exception {
        String link = ROOT + "/@edit";
        String token = api.perform(post(ROOT).contentType(MediaType.APPLICATION_JSON)
                .content("{\"originalUrl\":\"https://example.org/edit-old\",\"alias\":\"edit\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getHeader(TOKEN);
        api.perform(post(ROOT).contentType(MediaType.APPLICATION_JSON)
                .content("{\"originalUrl\":\"https://example.org/edit-taken\"}")).andExpect(status().isCreated());
        String moved = "{\"originalUrl\":\"https://example.org/edit-new\"}";
        api.perform(patch(link).contentType(MediaType.APPLICATION_JSON).content(moved)).andExpect(status().isForbidden());
        api.perform(patch(link).header(TOKEN, "wrong").contentType(MediaType.APPLICATION_JSON).content(moved))
                .andExpect(status().isForbidden());
        api.perform(patch(link).header(TOKEN, token).contentType(MediaType.APPLICATION_JSON).content(moved))
                .andExpect(status().isOk()).andExpect(jsonPath("$.originalUrl").value("https://example.org/edit-new"))
                .andExpect(header().doesNotExist(TOKEN));
        api.perform(get("/@edit")).andExpect(redirectedUrl("https://example.org/edit-new"));
        api.perform(patch(link).header(TOKEN, token).contentType(MediaType.APPLICATION_JSON)
                .content("{\"originalUrl\":\"https://example.org/edit-taken\"}")).andExpect(status().isConflict());
        for (String body : new String[]{"{}", "{\"originalUrl\":\"ftp://example.org/file\"}",
                "{\"expirationDate\":\"2000-01-01T00:00:00Z\"}",
                "{\"expirationDate\":\"2999-01-01T00:00:00Z\",\"clearExpiration\":true}"}) {
            api.perform(patch(link).header(TOKEN, token).contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest());
        }
        api.perform(patch(link).header(TOKEN, token).contentType(MediaType.APPLICATION_JSON)
                .content("{\"expirationDate\":\"2999-01-01T00:00:00Z\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.expirationDate").isNotEmpty())
                .andExpect(jsonPath("$.originalUrl").value("https://example.org/edit-new"));
        api.perform(patch(link).header(TOKEN, token).contentType(MediaType.APPLICATION_JSON)
                .content("{\"clearExpiration\":true}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.expirationDate").isEmpty());
        api.perform(patch(ROOT + "/missing").header(TOKEN, token).contentType(MediaType.APPLICATION_JSON).content(moved))
                .andExpect(status().isNotFound());
    }

    @Test void creatorControlsAliasAndPublicReadsDoNotRevealToken() throws Exception {
        String destination = "https://example.org/guide";
        String token = api.perform(post(ROOT).contentType(MediaType.APPLICATION_JSON)
                .content("{\"originalUrl\":\"" + destination + "\",\"alias\":\"guide\"}"))
                .andExpect(status().isCreated()).andExpect(header().exists(TOKEN))
                .andExpect(jsonPath("$.shortUrl").value("http://localhost:7070/@guide"))
                .andReturn().getResponse().getHeader(TOKEN);
        api.perform(head("/@guide")).andExpect(status().isFound()).andExpect(redirectedUrl(destination))
                .andExpect(header().string("Cache-Control", "no-store")).andExpect(content().string(""));
        api.perform(get("/@guide")).andExpect(status().isFound()).andExpect(redirectedUrl(destination));
        api.perform(get(ROOT + "/@guide")).andExpect(status().isOk())
                .andExpect(jsonPath("$.originalUrl").value(destination))
                .andExpect(jsonPath("$.clickCount").value(1)).andExpect(header().doesNotExist(TOKEN));
        api.perform(post(ROOT).contentType(MediaType.APPLICATION_JSON)
                .content("{\"originalUrl\":\"https://example.org/other\",\"alias\":\"guide\"}"))
                .andExpect(status().isConflict());
        api.perform(delete(ROOT + "/@guide")).andExpect(status().isForbidden());
        api.perform(delete(ROOT + "/@guide").header(TOKEN, "wrong")).andExpect(status().isForbidden());
        api.perform(delete(ROOT + "/@guide").header(TOKEN, token)).andExpect(status().isNoContent());
        api.perform(get("/@guide")).andExpect(status().isNotFound());
        api.perform(post(ROOT).contentType(MediaType.APPLICATION_JSON)
                .content("{\"originalUrl\":\"https://example.org/replacement\",\"alias\":\"guide\"}"))
                .andExpect(status().isConflict());
    }

    @Test void rejectsInvalidInputsAndReportsExpiry() throws Exception {
        for (String body : new String[]{"{", "{\"originalUrl\":\"ftp://example.org/file\"}",
                "{\"originalUrl\":\"https://user@example.org/\"}",
                "{\"originalUrl\":\"https://example.org/\",\"alias\":\"a/b\"}"}) {
            api.perform(post(ROOT).contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest());
        }
        Url expired = new Url();
        expired.setShortCode("past");
        expired.setOriginalUrl("https://example.org/past");
        expired.setExpirationDate(ZonedDateTime.now().minusHours(1));
        links.save(expired);
        api.perform(get("/past")).andExpect(status().isGone());
    }
}
