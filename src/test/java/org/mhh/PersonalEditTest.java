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
