package org.mhh;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

class PersonalAnalyticsTest extends AccountFixture {
    private static final String DAILY = "/api/v1/dashboard/analytics/report";
    private static final String TOP = "/api/v1/dashboard/analytics/top-links";
    private final LocalDate today = LocalDate.now(ZoneOffset.UTC);

    @Override MockHttpServletRequestBuilder auth(String path) {
        return super.auth(path).with(request -> { request.setRemoteAddr("192.0.2.84"); return request; });
    }

    private MockHttpServletRequestBuilder range(String path, LocalDate from, LocalDate to) {
        return get(path).param("from",from.toString()).param("to",to.toString());
    }

    private void create(Session owner, String alias) throws Exception {
        send(body(owner.use(post("/api/v1/links")),Map.of("originalUrl","https://example.org/"+alias,"alias",alias)),201);
    }

    private void clicks(String alias, LocalDate day, int count) {
        assertEquals(1,db.update("insert into daily_click select id,?,? from url where short_code=?",day,count,"@"+alias));
    }

    @Test void rankingUsesPeriodSumsAndStableCutoff() throws Exception {
        var user = signup("ranker");
        var other = signup("ranker-other");
        var first = today.minusDays(1);
        assertEquals(json.createArrayNode(),read(send(user.use(range(TOP,first,today)),200)));
        create(user,"rank-b"); create(user,"rank-a"); create(user,"rank-c"); create(other,"rank-x");
        clicks("rank-b",first,4); clicks("rank-a",first,1); clicks("rank-a",today,3);
        clicks("rank-c",first.minusDays(1),8); clicks("rank-x",first,9);
        var expected = json.readTree("[{\"shortCode\":\"@rank-a\",\"clicks\":4},{\"shortCode\":\"@rank-b\",\"clicks\":4}]");
        assertEquals(expected,read(send(user.use(range(TOP,first,today)),200)));
        var limited = read(send(user.use(range(TOP,first,today).param("limit","1")),200));
        assertEquals(1,limited.size());
        assertEquals(expected.get(0),limited.get(0));
        for (String invalid : new String[]{"0","51","text"}) {
            assertEquals("VALIDATION_FAILED",read(send(user.use(range(TOP,first,today).param("limit",invalid)),400)).required("code").asText());
        }
        send(range(TOP,first,today),401);
        send(user.use(range(TOP,today,first)),400);
    }

    @Test void linkActivityClipsVisitWindowAtUtcMidnightAndKeepsExactClicksSeparate() throws Exception {
        var owner = signup("referral");
        create(owner,"referral-link");
        var day = today.minusDays(2);
        String path = "/api/v1/links/@referral-link/analytics/report";
        clicks("referral-link",day,5);
        var midnight = day.atStartOfDay().atOffset(ZoneOffset.UTC);
        for (int seconds : new int[]{-1,0,86399,86400}) {
            db.update("""
                    insert into click_visit select id,?,?, 'Other','Other','Other',? from url where short_code=?
                    """, midnight.plusSeconds(seconds), new byte[32], seconds == 0 ? "Direct" : "news.example.org", "@referral-link");
        }
        var result = read(send(owner.use(range(path,day,day)),200));
        assertEquals(5,result.required("clicks").required("totalClicks").asInt());
        assertEquals(2,result.required("observedVisits").asInt());
        assertEquals(1,result.required("estimatedUniqueVisitors").asInt());
        assertEquals(json.readTree("[{\"referrer\":\"Direct\",\"visits\":1},{\"referrer\":\"news.example.org\",\"visits\":1}]"),result.required("topReferrers"));
        var empty = read(send(owner.use(range(path,today,today)),200));
        assertEquals(0,empty.required("observedVisits").asInt());
        assertEquals(json.createArrayNode(),empty.required("topReferrers"));
        send(range(path,day,day),401);
        send(owner.use(range(path,today,day)),400);
        assertEquals("LINK_NOT_FOUND",read(send(login("root").use(range(path,day,day)),404)).required("code").asText());
        send(owner.use(delete("/api/v1/links/@referral-link")),204);
        assertEquals("LINK_NOT_FOUND",read(send(owner.use(range(path,day,day)),404)).required("code").asText());
    }

    @Test void periodReportsExposeBearerContractsAndPermitTrustedBrowserReads() throws Exception {
        var paths = read(send(get("/v3/api-docs"),200)).required("paths");
        for (String route : new String[]{DAILY,TOP,"/api/v1/links/{code}/analytics/report"}) {
            var operation = paths.required(route).required("get");
            assertTrue(operation.at("/security/0/bearer").isArray());
            assertTrue(operation.required("responses").has("200"));
        }
        var preflight = send(options(DAILY).header("Origin","http://localhost:4200")
                .header("Access-Control-Request-Method","GET").header("Access-Control-Request-Headers","Authorization"),200);
        assertEquals("http://localhost:4200",preflight.getHeader("Access-Control-Allow-Origin"));
    }

    @Test void personalTimelineSeparatesOwnershipAndFillsMissingDays() throws Exception {
        var owner = signup("timeline");
        var other = signup("timeline-other");
        var first = today.minusDays(29);
        var query = range(DAILY,first,today);
        send(query.header("X-Workspace-Key","read_example"),401);
        send(owner.use(range(DAILY,first,today)).header("X-Workspace-Key","read_example"),400);
        create(owner,"trend-a"); create(owner,"trend-b"); create(other,"trend-foreign");
        var workspace = read(send(body(owner.use(post("/api/v1/workspaces")),Map.of("name","Trend")),201));
        send(body(owner.use(post("/api/v1/workspaces/"+workspace.get("id")+"/links")),
                Map.of("originalUrl","https://example.org/team","alias","trend-team")),201);
        clicks("trend-team",first,9); clicks("trend-foreign",first,8);
        clicks("trend-a",first,2); clicks("trend-b",first,3); clicks("trend-b",today,1);
        var response = send(owner.use(range(DAILY,first,today)),200);
        assertEquals("no-store",response.getHeader("Cache-Control"));
        var result = read(response);
        assertEquals(6,result.required("totalClicks").asInt());
        var days = result.required("days");
        assertEquals(30,days.size());
        for (int i=0;i<30;i++) {
            assertEquals(first.plusDays(i).toString(),days.get(i).required("day").asText());
            assertEquals(i==0 ? 5 : i==29 ? 1 : 0,days.get(i).required("clicks").asInt());
        }
        send(owner.use(delete("/api/v1/links/@trend-b")),204);
        assertEquals(0,read(send(owner.use(range(DAILY,today,today)),200)).required("totalClicks").asInt());
        send(owner.use(range(DAILY,first.minusDays(1),today)),400);
        send(owner.use(range(DAILY,today,first)),400);
        send(owner.use(range(DAILY,today,today.plusDays(1))),400);
        send(owner.use(get(DAILY).param("from","bogus").param("to",today.toString())),400);
        send(owner.use(get(DAILY)),400);
    }
}