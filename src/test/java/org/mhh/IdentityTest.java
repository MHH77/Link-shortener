package org.mhh;

import com.nimbusds.jose.*;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

class IdentityTest extends AccountFixture {
    @Test void registrationAndProfile() throws Exception {
        var data = registration("Alice");
        data.put("role","ADMIN");
        send(body(auth("register"),data),400);
        data.remove("role");
        data.put("password","short");
        send(body(auth("register"),data),400);
        data.put("email","invalid");
        send(body(auth("register"),data),400);
        var alice = signup("Alice");
        send(body(auth("register"),registration("alice")),409);
        assertTrue(db.queryForObject("select password_hash from account where email='alice@example.org'",String.class)
                .startsWith("$2"));
        var me = read(send(alice.use(get(ME)),200));
        assertEquals("USER",me.path("role").asText());
        assertFalse(me.has("passwordHash"));
        assertTrue(me.path("lastLogin").isTextual());
        send(body(alice.use(patch(ME)),Map.of("displayName","new","email","other@example.org")),400);
        assertEquals("new",read(send(body(alice.use(patch(ME)),Map.of("displayName","new")),200)).get("displayName").asText());
        send(credentials("alice",UUID.randomUUID().toString()),401);
        send(credentials("missing",PASS),401);
        send(get(ME),401);
        send(alice.use(get(ADMIN)),403);
    }

    @Test void administrativeChangesRevokeAndProtectLastAdmin() throws Exception {
        var admin = login("root");
        var bob = signup("bob");
        send(admin.use(get(ADMIN).param("size","1")),200);
        send(admin.use(get(ADMIN+"/"+bob.id())),200);
        for (var user : List.of(admin,bob)) {
            send(body(admin.use(patch(ADMIN+"/"+user.id()+"/status")),Map.of("status","DISABLED")),
                    user == admin ? 409 : 200);
        }
        send(bob.use(get(ME)),401);
        send(credentials("bob",PASS),401);
        send(body(admin.use(patch(ADMIN+"/"+admin.id()+"/roles")),Map.of("role","USER")),409);
        send(body(admin.use(patch(ADMIN+"/"+bob.id()+"/roles")),Map.of("role","ADMIN")),200);
        send(body(admin.use(patch(ADMIN+"/"+bob.id()+"/status")),Map.of("status","ACTIVE")),200);
        send(login("bob").use(get(ADMIN)),200);
    }

    @Test void rotationReplayAndIndependentSessions() throws Exception {
        var first = signup("rotate");
        var second = login("rotate");
        var next = send(auth("refresh").cookie(first.cookie()),200).getCookie("refresh");
        assertNotEquals(first.cookie().getValue(), next.getValue());
        assertEquals("REFRESH_TOKEN_REUSED",read(send(auth("refresh").cookie(first.cookie()),401)).path("code").asText());
        send(auth("refresh").cookie(next),401);
        send(first.use(get(ME)),401);
        send(second.use(get(ME)),200);
        assertEquals(0,send(auth("logout").cookie(second.cookie()),204).getCookie("refresh").getMaxAge());
        send(auth("refresh").cookie(second.cookie()),401);
        send(second.use(get(ME)),401);
    }

    @Test void concurrentRotationRevokesWinner() throws Exception {
        var user = signup("race");
        var pool = Executors.newFixedThreadPool(2);
        try {
            Callable<Integer> refresh = () -> api.perform(auth("refresh").cookie(user.cookie())).andReturn().getResponse().getStatus();
            var results = pool.invokeAll(List.of(refresh,refresh));
            assertEquals(Set.of(200,401), Set.of(results.get(0).get(),results.get(1).get()));
            send(user.use(get(ME)),401);
        } finally { pool.shutdownNow(); }
    }

    @Test void logoutAllExpiryAndPassword() throws Exception {
        var first = signup("change");
        var second = login("change");
        send(first.use(auth("logout-all")),204);
        send(auth("refresh").cookie(second.cookie()),401);
        send(first.use(get(ME)),401);
        var expired = login("change");
        db.update("update login_session set expires_at=current_timestamp where account_id=?", UUID.fromString(first.id()));
        assertEquals("REFRESH_TOKEN_EXPIRED", read(send(auth("refresh").cookie(expired.cookie()),401)).get("code").asText());
        var current = login("change");
        String replacement = UUID.randomUUID().toString();
        send(body(current.use(put(ME+"/password")),Map.of("currentPassword",replacement,"newPassword",PASS)),403);
        send(body(current.use(put(ME+"/password")),Map.of("currentPassword",PASS,"newPassword",replacement)),204);
        send(current.use(get(ME)),401);
        send(auth("refresh").cookie(current.cookie()),401);
        send(credentials("change",PASS),401);
        send(credentials("change",replacement),200);
    }

    @Test void rejectsInvalidSignedClaims() throws Exception {
        var user = signup("claims");
        send(get(ME).header("Authorization","Bearer malformed"),401);
        var original = SignedJWT.parse(user.bearer().substring(7));
        for (String issue : List.of("issuer","audience","signature","expiration")) {
            var claims = new JWTClaimsSet.Builder(original.getJWTClaimsSet());
            if (issue.equals("issuer")) claims.issuer("other");
            if (issue.equals("audience")) claims.audience("other");
            if (issue.equals("expiration")) claims.issueTime(new Date(System.currentTimeMillis()-60000))
                    .expirationTime(new Date(System.currentTimeMillis()-1000));
            var jwt = new SignedJWT(original.getHeader(),claims.build());
            jwt.sign(new MACSigner(issue.equals("signature") ? new java.security.SecureRandom().generateSeed(32) : SECRET));
            var result = send(get(ME).header("Authorization","Bearer "+jwt.serialize()),401);
            if (issue.equals("expiration")) assertEquals("ACCESS_TOKEN_EXPIRED",read(result).path("code").asText());
        }
    }

    @Test void browserGuardAndQuota() throws Exception {
        send(post(AUTH+"refresh"),403);
        var preflight = send(options(AUTH+"login").header("Origin","http://localhost:3000")
                .header("Access-Control-Request-Method","POST").header("Access-Control-Request-Headers","X-CSRF-Guard"),200);
        assertEquals("true",preflight.getHeader("Access-Control-Allow-Credentials"));
        send(auth("refresh").header("Origin","https://unexpected.example"),403);
        for (int attempt=0; attempt<121; attempt++) {
            var response = api.perform(auth("login").with(request -> {
                request.setRemoteAddr("192.0.2.1");
                return request;
            })).andReturn().getResponse();
            if (response.getStatus()==429) {
                assertNotNull(response.getHeader("Retry-After"));
                return;
            }
        }
        fail("Quota not enforced");
    }
}
