package org.mhh;

import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

class PremiumTest extends AccountFixture {
    static final String LINKS = "/api/v1/links";

    @Test void protectedVisit() throws Exception {
        var payload = Map.of("originalUrl","https://example.org/main","alias","locked","password","1234",
                "maxClicks",1,"androidUrl","https://example.org/android");
        assertEquals("REGISTRATION_REQUIRED_FOR_PREMIUM_FEATURE",read(send(body(post(LINKS),payload),403)).get("code").asText());
        var user = signup("premium");
        assertNull(send(body(user.use(post(LINKS)),payload),201).getHeader("X-Management-Token"));
        send(get("/@locked"),403);
        send(head("/@locked"),403);
        send(get("/api/v1/urls/@locked"),404);
        String verify = LINKS+"/@locked/verify";
        send(body(post(verify),Map.of("password","4321")),403);
        var request = body(post(verify).header("User-Agent","Android"),Map.of("password","1234"));
        assertEquals("https://example.org/android",read(send(request,200)).get("destination").asText());
        send(request,410);
    }

    @Test void ownershipAndFallback() throws Exception {
        var user = signup("routing");
        var other = signup("other-routing");
        var payload = Map.of("originalUrl","https://example.org/main","alias","swap",
                "activeFrom","2099-01-01T00:00:00Z","fallbackUrl","https://example.org/backup");
        send(body(user.use(post("/api/v1/urls")),payload),201);
        send(get("/@swap"),423);
        var change = Map.of("originalUrl","https://example.org/new");
        send(body(other.use(patch(LINKS+"/@swap")),change),404);
        send(body(user.use(patch(LINKS+"/@swap")),change),200);
        db.update("update url set active_from=null where short_code='@swap'");
        assertEquals(change.get("originalUrl"),send(get("/@swap"),302).getRedirectedUrl());
        db.update("update url set expiration_date=current_timestamp where short_code='@swap'");
        assertEquals(payload.get("fallbackUrl"),send(get("/@swap"),302).getRedirectedUrl());
    }
}
