package org.mhh;

import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

class DashboardTest extends AccountFixture {
    @Test void personalDashboard() throws Exception {
        String links = "/api/v1/links";
        String path = links + "/@chart";
        send(get(links),401);
        var owner = signup("chart-owner");
        var stranger = signup("chart-reader");
        send(body(owner.use(post(links)),Map.of("alias","chart","originalUrl","https://example.org/stats")),201);
        send(stranger.use(get(path+"/analytics")),404);
        send(stranger.use(delete(path)),404);
        for (int visit = 0; visit < 2; visit++)
            send(get("/@chart").header("User-Agent","iPhone Safari").header("Referer","https://news.example.org/private"),302);
        org.awaitility.Awaitility.await().untilAsserted(() -> {
            var report = read(send(owner.use(get(path+"/analytics")),200));
            assertEquals(2,report.at("/os/iOS").asInt());
            assertEquals(2,report.at("/referrers/news.example.org").asInt());
            assertEquals(1,report.get("uniqueClicks").asInt());
        });
        assertEquals(2,read(send(owner.use(get("/api/v1/dashboard/summary")),200)).get("clicksToday").asInt());
        assertEquals("ACTIVE",read(send(owner.use(get(links)),200)).at("/items/0/status").asText());
        assertTrue(send(owner.use(get(path+"/qr.svg")),200).getContentAsString().startsWith("<svg"));
        assertNotNull(javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(
                send(owner.use(get(path+"/qr.png")),200).getContentAsByteArray())));
        send(body(owner.use(patch(path)),Map.of("enabled",false)),200);
        send(get("/@chart"),410);
        send(owner.use(delete(path)),204);
        send(get("/@chart"),404);
        send(get("/actuator/health/readiness"),200);
    }
}
