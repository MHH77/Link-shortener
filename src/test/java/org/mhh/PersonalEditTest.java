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
