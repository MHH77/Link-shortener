package org.mhh;

import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

class PersonalEditTest extends AccountFixture {
    private static final String LINKS = "/api/v1/links";
    private static final String PRIMARY = "https://example.org/start";

    @Override
    org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder auth(String path) {
        return super.auth(path).with(request -> {
            request.setRemoteAddr("192.0.2.57");
            return request;
        });
    }

    @Test void scheduleUsesMergedBoundsAndCannotResetACap() throws Exception {
        var owner = signup("edit-window");
        String path = LINKS + "/@window";
        send(body(owner.use(post(LINKS)),Map.of("alias","window","originalUrl",PRIMARY,"maxClicks",1)),201);
        String start = "2098-01-01T03:30:00+03:30";
        String end = "2099-01-01T00:00:00Z";
        var window = Map.of("activeFrom",start,"expiresAt",end);
        send(body(signup("edit-foreign").use(patch(path)),window),404);
        send(body(owner.use(patch(path)),window),200);
        send(get("/@window"),423);
        var detail = read(send(owner.use(get(path)),200));
        assertEquals("2098-01-01T00:00:00Z",detail.required("activeFrom").asText());
        assertEquals("SCHEDULED",detail.required("status").asText());
        for (var invalid : java.util.List.of(Map.of("activeFrom",end,"enabled",false),
                Map.of("expiresAt","2098-01-01T00:00:00Z"),Map.of("expiresAt","2001-01-01T00:00:00Z"),
                Map.of("expiresAt",end,"clearExpiration",true),Map.of("activeFrom","2098-01-01T00:00:00"),
                Map.of("clearActiveFrom",false),Map.of("activeFrom","2098-01-01T00:00:00.0000001Z")))
            send(body(owner.use(patch(path)),invalid),400);
        assertEquals(detail,read(send(owner.use(get(path)),200)));
        send(body(owner.use(patch(path)),Map.of("clearActiveFrom",true)),200);
        assertEquals(PRIMARY,send(get("/@window"),302).getHeader("Location"));
        var cleared = read(send(body(owner.use(patch(path)),Map.of("clearExpiration",true)),200));
        assertTrue(cleared.required("expirationDate").isNull());
        send(get("/@window"),410);
    }

    @Test void simultaneousEditsPreserveIndependentSettings() throws Exception {
        var owner = signup("edit-concurrent");
        String path = LINKS + "/@parallel";
        send(body(owner.use(post(LINKS)),Map.of("alias","parallel","originalUrl",PRIMARY)),201);
        var workers = java.util.concurrent.Executors.newFixedThreadPool(2);
        var gate = new java.util.concurrent.CyclicBarrier(2);
        try {
            var tasks = java.util.List.of(Map.of("expiresAt","2099-01-01T00:00:00Z"),Map.of("iosUrl",PRIMARY+"/ios"))
                    .stream().map(change -> workers.submit(() -> {
                        gate.await(5,java.util.concurrent.TimeUnit.SECONDS);
                        return send(body(owner.use(patch(path)),change),200);
                    })).toList();
            for (var task : tasks) task.get(10,java.util.concurrent.TimeUnit.SECONDS);
        } finally {
            workers.shutdownNow();
        }
        var detail = read(send(owner.use(get(path)),200));
        assertEquals("2099-01-01T00:00:00Z",detail.required("expiresAt").asText());
        assertEquals(PRIMARY+"/ios",detail.required("iosUrl").asText());
    }

    @Test void browserAndGeneratedContract() throws Exception {
        String origin = "http://localhost:4200";
        var allowed = send(options(LINKS+"/@window").header("Origin",origin)
                .header("Access-Control-Request-Method","PATCH")
                .header("Access-Control-Request-Headers","authorization,content-type"),200);
        assertEquals(origin,allowed.getHeader("Access-Control-Allow-Origin"));
        var spec = read(send(get("/v3/api-docs"),200));
        assertTrue(spec.at("/paths/~1api~1v1~1links~1{code}/patch/security/0").has("bearer"));
        var fields = spec.at("/components/schemas/LinkPatch/properties");
        assertTrue(fields.at("/password/writeOnly").asBoolean());
        assertEquals("date-time",fields.at("/expiresAt/format").asText());
        assertTrue(fields.has("clearAndroid"));
    }

    @Test void deviceRoutesAreIndependentAndAtomic() throws Exception {
        var owner = signup("edit-routing");
        var stranger = signup("edit-routing-other");
        String path = LINKS + "/@devices";
        send(body(owner.use(post(LINKS)),Map.of("alias","devices","originalUrl",PRIMARY)),201);
        var routes = Map.of("iosUrl",PRIMARY+"/ios","androidUrl",PRIMARY+"/android","desktopUrl",PRIMARY+"/web");
        send(body(stranger.use(patch(path)),routes),404);
        send(body(owner.use(patch(path)),routes),200);
        for (var entry : Map.of("iPhone","iosUrl","Android","androidUrl","Windows","desktopUrl").entrySet()) {
            var visit = send(get("/@devices").header("User-Agent",entry.getKey()),302);
            assertEquals(routes.get(entry.getValue()),visit.getHeader("Location"));
        }
        send(body(owner.use(patch(path)),Map.of("clearIos",true,"iosUrl",PRIMARY)),400);
        send(body(owner.use(patch(path)),Map.of("clearIos",true,"desktopUrl","http://localhost:7070/@devices")),400);
        send(body(owner.use(patch(path)),Map.of("androidUrl","file:///invalid")),400);
        assertEquals(PRIMARY+"/ios",send(get("/@devices").header("User-Agent","iPad"),302).getHeader("Location"));
        send(body(owner.use(patch(path)),Map.of("clearIos",true,"androidUrl",PRIMARY+"/v2")),200);
        assertEquals(PRIMARY,send(get("/@devices").header("User-Agent","iPhone"),302).getHeader("Location"));
        var detail = read(send(owner.use(get(path)),200));
        assertTrue(detail.required("iosUrl").isNull());
        assertEquals(PRIMARY+"/v2",detail.required("androidUrl").asText());
        assertEquals(PRIMARY+"/web",detail.required("desktopUrl").asText());
        assertEquals(5,detail.required("clickCount").asLong());
    }

    @Test void passwordLifecyclePreservesVisitsAndPrivacy() throws Exception {
        var owner = signup("edit-password");
        var other = signup("edit-stranger");
        String path = LINKS + "/@protect";
        send(body(owner.use(post(LINKS)), Map.of("alias","protect","originalUrl",PRIMARY)),201);
        var first = Map.of("password", UUID.randomUUID().toString());
        var next = Map.of("password", UUID.randomUUID().toString());
        send(body(patch(path).header("X-Workspace-Key","read_invalid"), first),401);
        for (var request : java.util.List.of(other.use(patch(path)), owner.use(patch(LINKS+"/@missing"))))
            assertEquals("LINK_NOT_FOUND", read(send(body(request,first),404)).path("code").asText());
        var response = send(body(owner.use(patch(path)),first),200);
        assertEquals("no-store",response.getHeader("Cache-Control"));
        assertFalse(response.getContentAsString().contains(first.get("password")));
        assertTrue(read(send(owner.use(get(path)),200)).path("passwordProtected").asBoolean());
        send(get("/@protect"),403);
        send(head("/@protect"),403);
        send(body(owner.use(patch(path)),next),200);
        send(body(post(path+"/verify"),first),403);
        send(body(owner.use(patch(path)),Map.of("clearPassword",true,"password",PASS)),400);
        send(body(owner.use(patch(path)),Map.of("password","é".repeat(37),"enabled",false)),400);
        assertEquals(PRIMARY,read(send(body(post(path+"/verify"),next),200)).path("destination").asText());
        send(body(owner.use(patch(path)),Map.of("clearPassword",true)),200);
        assertEquals(PRIMARY,send(get("/@protect"),302).getHeader("Location"));
        var detail = read(send(owner.use(get(path)),200));
        assertFalse(detail.required("passwordProtected").asBoolean());
        assertEquals(2,detail.required("clickCount").asLong());
        assertFalse(detail.has("passwordHash"));
    }
}
