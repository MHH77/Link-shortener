package org.mhh;

import org.junit.jupiter.api.Test;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

class OwnershipTest extends AccountFixture {
    static final String ROOT = "/api/v1/workspaces";
    static final String KEY = "X-Workspace-Key";
    static final String LEGACY = ROOT+"/me";
    private final LocalDate day = LocalDate.now(ZoneOffset.UTC);
    private final String range = "?from="+day+"&to="+day;

    String create(Session user, String name) throws Exception {
        return ROOT+"/"+read(send(body(user.use(post(ROOT)),Map.of("name",name)),201)).get("id").asLong();
    }

    @Test void scopesWorkspaceLinksReportsAndCache() throws Exception {
        var owner = signup("owner");
        var other = signup("other");
        var admin = login("root");
        var first = create(owner,"First");
        var second = create(owner,"Second");
        var foreign = create(other,"Foreign");
        assertEquals(2,read(send(owner.use(get(ROOT)),200)).size());
        assertEquals("Foreign",read(send(other.use(get(ROOT)),200)).at("/0/name").asText());
        send(owner.use(get(LEGACY+"/links")),400);
        send(get(first),401);
        send(body(owner.use(patch(first)),Map.of("name","test","ownerId",other.id())),400);
        send(body(owner.use(patch(first)),Map.of("name","renamed")),200);
        var data = Map.of("originalUrl","https://example.org/tenant","alias","tenant");
        String link = first+"/links/@tenant";
        String token = send(body(owner.use(post(first+"/links")),data),201).getHeader("X-Management-Token");
        assertNotNull(token);
        for (var outsider : List.of(other,admin)) {
            for (var request : List.of(get(first),delete(first),body(patch(first),Map.of("name","bad")),
                    post(first+"/key"),delete(first+"/analytics-key"),get(first+"/links"),
                    body(post(first+"/links"),data),get(link),delete(link),body(patch(link),Map.of("clearExpiration",true)),
                    get(link+"/analytics"),get(first+"/analytics/report"+range),get(first+"/analytics/top-links"+range)))
                send(outsider.use(request),404);
        }
        send(other.use(delete(foreign+"/links/@tenant")),404);
        send(owner.use(get(second+"/links/@tenant")),404);
        send(get("/@tenant"),302);
        assertFalse(read(send(get("/api/v1/urls/@tenant"),200)).has("clickCount"));
        assertEquals(1,read(send(owner.use(get(first+"/analytics/top-links"+range+"&limit=1")),200)).at("/0/clicks").asInt());
        assertEquals(0,read(send(other.use(get(foreign+"/analytics/top-links"+range)),200)).size());
        assertEquals(1,read(send(owner.use(get(link+"/analytics/report"+range)),200)).get("totalClicks").asInt());
        send(owner.use(get(first+"/analytics/top-links"+range+"&limit=51")),400);
        send(body(owner.use(patch(link)),Map.of("originalUrl","https://example.org/new-tenant",
                "expirationDate",Instant.now().plusSeconds(3600).toString())),200);
        assertEquals("https://example.org/new-tenant",send(get("/@tenant"),302).getHeader("Location"));
        send(owner.use(delete(first)),204);
        send(get("/@tenant"),302);
        send(get("/api/v1/urls/@tenant/analytics").header("X-Management-Token",token),200);
        send(body(owner.use(post(second+"/links")),data),409);
        send(body(owner.use(post(second+"/links")),Map.of("alias","removed","originalUrl","https://example.org/removed")),201);
        send(get("/@removed"),302);
        send(owner.use(delete(second+"/links/@removed")),204);
        send(get("/@removed"),404);
    }

    @Test void claimRequiresFullProofAndRetainsKeysUntilRotation() throws Exception {
        var user = signup("claimant");
        var key = read(send(post(ROOT),201)).get("workspaceKey").asText();
        var reader = read(send(post(LEGACY+"/analytics-key").header(KEY,key),200)).get("analyticsKey").asText();
        for (var invalid : List.of(reader,"invalid")) send(user.use(post(ROOT+"/claim").header(KEY,invalid)),403);
        var path = ROOT+"/"+read(send(user.use(post(ROOT+"/claim").header(KEY,key)),200)).get("id").asLong();
        send(user.use(post(ROOT+"/claim").header(KEY,key)),409);
        send(get(LEGACY+"/links").header(KEY,key),200);
        var report = LEGACY+"/analytics/report"+range;
        send(get(report).header(KEY,reader),200);
        send(user.use(post(path+"/key").header(KEY,reader)),400);
        send(user.use(get(LEGACY+"/links").header(KEY,key)),400);
        send(body(post("/api/v1/urls").header(KEY,reader),Map.of("originalUrl","https://example.org/deny")),403);
        var replacement = read(send(user.use(post(path+"/key")),200)).get("workspaceKey").asText();
        send(get(LEGACY+"/links").header(KEY,key),403);
        send(get(report).header(KEY,reader),403);
        send(get(LEGACY+"/links").header(KEY,replacement),200);
        var analytics = read(send(user.use(post(path+"/analytics-key")),200)).get("analyticsKey").asText();
        send(get(report).header(KEY,analytics),200);
        send(user.use(delete(path+"/analytics-key")),204);
        send(get(report).header(KEY,analytics),403);
        send(user.use(delete(path+"/key")),204);
        send(get(LEGACY+"/links").header(KEY,replacement),403);
        send(user.use(get(path)),200);
    }

    @Test void onlyOneConcurrentClaimSucceeds() throws Exception {
        var users = List.of(signup("left"),signup("right"));
        var key = read(send(post(ROOT),201)).get("workspaceKey").asText();
        var pool = Executors.newFixedThreadPool(2);
        try {
            var tasks = users.stream().<Callable<Integer>>map(user -> () -> api.perform(
                    user.use(post(ROOT+"/claim").header(KEY,key))).andReturn().getResponse().getStatus()).toList();
            var results = pool.invokeAll(tasks);
            assertEquals(Set.of(200,409),Set.of(results.get(0).get(),results.get(1).get()));
            assertEquals(1,read(send(users.get(0).use(get(ROOT)),200)).size()
                    +read(send(users.get(1).use(get(ROOT)),200)).size());
        } finally { pool.shutdownNow(); }
    }

    @Test void openApiDescribesClaimAndAuth() throws Exception {
        var spec = read(send(get("/v3/api-docs"),200));
        assertTrue(spec.at("/components/securitySchemes/bearer").isObject());
        var claim = spec.get("paths").get(ROOT+"/claim").at("/post/security/0");
        assertTrue(claim.has("workspaceKey") && claim.has("bearer"));
        assertTrue(spec.get("paths").get(AUTH+"login").at("/post/security/0").has("csrfGuard"));
    }
}
