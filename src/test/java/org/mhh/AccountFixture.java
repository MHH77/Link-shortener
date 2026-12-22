package org.mhh;

import com.fasterxml.jackson.databind.*;
import jakarta.servlet.http.Cookie;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

@SpringBootTest(properties={"spring.datasource.url=jdbc:h2:mem:identity;DB_CLOSE_DELAY=-1",
        "INITIAL_ADMIN_EMAIL=root@example.org", "AUTH_PER_MINUTE=60", "COOKIE_SECURE=true"})
@AutoConfigureMockMvc(print=org.springframework.boot.test.autoconfigure.web.servlet.MockMvcPrint.NONE)
abstract class AccountFixture {
    @Autowired MockMvc api;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate db;
    static final String AUTH = "/api/v1/auth/";
    static final String ME = "/api/v1/users/me";
    static final String ADMIN = "/api/v1/admin/users";
    static final String PASS = UUID.randomUUID().toString();
    static final byte[] SECRET = new java.security.SecureRandom().generateSeed(32);

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("INITIAL_ADMIN_PASSWORD", () -> PASS);
        registry.add("JWT_SECRET", () -> Base64.getEncoder().encodeToString(SECRET));
    }

    MockHttpServletRequestBuilder auth(String path) {
        return post(AUTH + path).header("X-CSRF-Guard","1");
    }

    MockHttpServletRequestBuilder body(MockHttpServletRequestBuilder request, Object data) throws Exception {
        return request.contentType("application/json").content(json.writeValueAsBytes(data));
    }

    MockHttpServletResponse send(MockHttpServletRequestBuilder req, int expected) throws Exception {
        var response = api.perform(req).andReturn().getResponse();
        assertEquals(expected, response.getStatus());
        return response;
    }

    JsonNode read(MockHttpServletResponse response) throws Exception {
        return json.readTree(response.getContentAsByteArray());
    }

    record Session(String bearer, Cookie cookie, String id) {
        MockHttpServletRequestBuilder use(MockHttpServletRequestBuilder req) {
            return req.header("Authorization", bearer);
        }
    }

    Map<String,String> registration(String name) {
        return new HashMap<>(Map.of("email",name+"@example.org","displayName",name,"password",PASS));
    }

    Session signup(String name) throws Exception {
        send(body(auth("register"),registration(name)),201);
        return login(name);
    }

    MockHttpServletRequestBuilder credentials(String name, String password) throws Exception {
        return body(auth("login"),Map.of("email",name+"@example.org","password",password));
    }

    Session login(String name) throws Exception {
        var response = send(credentials(name,PASS),200);
        var access = read(response);
        assertEquals("Bearer", access.path("tokenType").asText());
        assertTrue(response.getCookie("refresh").isHttpOnly());
        assertTrue(response.getCookie("refresh").getSecure());
        assertFalse(access.has("refreshToken"));
        return new Session("Bearer "+access.get("accessToken").asText(),response.getCookie("refresh"),
                access.at("/user/id").asText());
    }
}
