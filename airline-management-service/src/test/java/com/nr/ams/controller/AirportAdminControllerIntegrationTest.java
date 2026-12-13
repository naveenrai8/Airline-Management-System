package com.nr.ams.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.nr.ams.TestcontainersConfiguration;
import com.nr.ams.repository.AirportInfoRepository;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class AirportAdminControllerIntegrationTest {

    private static final String NBSP = "\u00A0";

    private static final String VABB_ITEM = item("VABB", "Chhatrapati Shivaji Maharaj International Airport",
            "Mumbai", "Maharashtra", "India");
    private static final String VOMM_ITEM = item("VOMM", "Chennai International Airport",
            "Chennai", "Tamil Nadu", "India");
    private static final String EGLC_JSON = """
            { "icao": "EGLC", "airportName": "London City Airport", "city": "London", "state": "England", "country": "United Kingdom" }""";
    private static final String VALID_UPDATE = """
            { "airportName": "Another Name", "city": "Bengaluru", "state": "Karnataka", "country": "India" }""";

    @Autowired MockMvc mvc;
    @Autowired AirportInfoRepository repo;
    @Autowired JdbcTemplate jdbc;

    @BeforeEach
    void seed() {
        AirportTestData.cleanUp(jdbc);
        AirportTestData.seed(repo);
    }

    @AfterEach
    void cleanUp() {
        AirportTestData.cleanUp(jdbc);
    }

    // ---------- helpers ----------

    /** Builds a JSON item; a Java null leaves the field out of the body. */
    private static String item(String icao, String name, String city, String state, String country) {
        List<String> parts = new ArrayList<>();
        if (icao != null) parts.add("\"icao\":\"" + icao + "\"");
        if (name != null) parts.add("\"airportName\":\"" + name + "\"");
        if (city != null) parts.add("\"city\":\"" + city + "\"");
        if (state != null) parts.add("\"state\":\"" + state + "\"");
        if (country != null) parts.add("\"country\":\"" + country + "\"");
        return "{" + String.join(",", parts) + "}";
    }

    private static String list(String... items) {
        return "[" + String.join(",", items) + "]";
    }

    private Map<String, Object> row(String id) {
        return AirportTestData.row(jdbc, id);
    }

    private long version(String id) {
        return ((Number) row(id).get("version")).longValue();
    }

    private boolean operational(String id) {
        return (Boolean) row(id).get("is_operational");
    }

    private String etagOf(String icao) throws Exception {
        MvcResult r = mvc.perform(get("/admin/airports/{icao}", icao)).andExpect(status().isOk()).andReturn();
        String etag = r.getResponse().getHeader(HttpHeaders.ETAG);
        assertNotNull(etag, "GET /admin/airports/" + icao + " must return an ETag");
        return etag;
    }

    private static String etagHeader(ResultActions result) {
        return result.andReturn().getResponse().getHeader(HttpHeaders.ETAG);
    }

    private ResultActions doDelete(String icao, String ifMatch) throws Exception {
        MockHttpServletRequestBuilder req = delete("/admin/airports/{icao}", icao);
        if (ifMatch != null) req.header(HttpHeaders.IF_MATCH, ifMatch);
        return mvc.perform(req);
    }

    private ResultActions doSwitchOn(String icao, String ifMatch) throws Exception {
        MockHttpServletRequestBuilder req = put("/admin/airports/{icao}/operational", icao);
        if (ifMatch != null) req.header(HttpHeaders.IF_MATCH, ifMatch);
        return mvc.perform(req);
    }

    private ResultActions doPut(String icao, String ifMatch, String body) throws Exception {
        MockHttpServletRequestBuilder req = put("/admin/airports/{icao}", icao)
                .contentType(MediaType.APPLICATION_JSON).content(body.getBytes(StandardCharsets.UTF_8));
        if (ifMatch != null) req.header(HttpHeaders.IF_MATCH, ifMatch);
        return mvc.perform(req);
    }

    private ResultActions doPost(String body) throws Exception {
        return mvc.perform(post("/admin/airports").contentType(MediaType.APPLICATION_JSON)
                .content(body.getBytes(StandardCharsets.UTF_8)));
    }

    /** kind is DELETE, OPERATIONAL or PUT. */
    private ResultActions change(String kind, String icao, String ifMatch) throws Exception {
        return switch (kind) {
            case "DELETE" -> doDelete(icao, ifMatch);
            case "OPERATIONAL" -> doSwitchOn(icao, ifMatch);
            case "PUT" -> doPut(icao, ifMatch, VALID_UPDATE);
            default -> throw new IllegalArgumentException(kind);
        };
    }

    private static void expectProblem(ResultActions r, int status, String title, String detail, String instance)
            throws Exception {
        r.andExpect(status().is(status))
                .andExpect(jsonPath("$.status").value(status))
                .andExpect(jsonPath("$.title").value(title))
                .andExpect(jsonPath("$.detail").value(detail))
                .andExpect(jsonPath("$.instance").value(instance));
    }

    private void expectSearch(String city, String expectedJson) throws Exception {
        mvc.perform(get("/airports").param("city", city))
                .andExpect(status().isOk())
                .andExpect(content().json(expectedJson, JsonCompareMode.STRICT));
    }

    private static final String CYXU_JSON = """
            { "icao": "CYXU", "airportName": "London International Airport", "city": "London", "state": "Ontario", "country": "Canada" }""";
    private static final String EGLL_JSON = """
            { "icao": "EGLL", "airportName": "Heathrow Airport", "city": "London", "state": "England", "country": "United Kingdom" }""";

    // ---------- soft delete and switch back on ----------

    @Test
    void delete_setsNotOperational_keepsRow() throws Exception {
        String etag = etagOf("EGLC");
        doDelete("EGLC", etag).andExpect(status().isOk()).andExpect(content().string(""));
        assertNotNull(row("EGLC"));
        assertFalse(operational("EGLC"));
    }

    @Test
    void deletedAirport_isNotReturnedBySearch() throws Exception {
        doDelete("EGLC", etagOf("EGLC")).andExpect(status().isOk());
        expectSearch("London", list(CYXU_JSON, EGLL_JSON));
    }

    @Test
    void setOperational_makesAirportSearchable() throws Exception {
        ResultActions del = doDelete("EGLC", etagOf("EGLC")).andExpect(status().isOk());
        String afterDelete = etagHeader(del);
        doSwitchOn("EGLC", afterDelete).andExpect(status().isNoContent()).andExpect(content().string(""));
        assertTrue(operational("EGLC"));
        expectSearch("London", list(CYXU_JSON, EGLL_JSON, EGLC_JSON));
    }

    @Test
    void deleteAndSetOperational_areIdempotent() throws Exception {
        String t0 = etagOf("EGLC");
        ResultActions first = doDelete("EGLC", t0).andExpect(status().isOk()).andExpect(content().string(""));
        String t1 = etagHeader(first);
        assertNotNull(t1);

        // Repeat with the ETag of the first DELETE's response: same status, same flag, same ETag.
        doDelete("EGLC", t1).andExpect(status().isOk()).andExpect(content().string(""))
                .andExpect(header().string(HttpHeaders.ETAG, t1));
        assertFalse(operational("EGLC"));

        // Repeat with the ETag from before the first DELETE: 412.
        expectProblem(doDelete("EGLC", t0), 412, "Precondition Failed",
                "Airport EGLC was changed by another request. Reload it and try again.", "/admin/airports/EGLC");
        assertFalse(operational("EGLC"));

        // Switch on twice; each call is checked.
        ResultActions on1 = doSwitchOn("EGLC", t1).andExpect(status().isNoContent());
        String t2 = etagHeader(on1);
        doSwitchOn("EGLC", t2).andExpect(status().isNoContent()).andExpect(header().string(HttpHeaders.ETAG, t2));
        assertTrue(operational("EGLC"));

        // An airport that is already on: 204, nothing changes, same ETag.
        String eglL = etagOf("EGLL");
        doSwitchOn("EGLL", eglL).andExpect(status().isNoContent()).andExpect(header().string(HttpHeaders.ETAG, eglL));
        assertTrue(operational("EGLL"));
    }

    @Test
    void adminCalls_lowerCasePathIcao_work() throws Exception {
        doDelete("eglc", etagOf("EGLC")).andExpect(status().isOk());
        assertFalse(operational("EGLC"));

        doSwitchOn("eglc", etagOf("eglc")).andExpect(status().isNoContent());
        assertTrue(operational("EGLC"));

        doPut("vobl", etagOf("VOBL"), VALID_UPDATE).andExpect(status().isOk())
                .andExpect(jsonPath("$.icao").value("VOBL"));
    }

    // ---------- bulk add ----------

    @Test
    void bulkAdd_savesAllAsOperational() throws Exception {
        doPost(list(VABB_ITEM, VOMM_ITEM))
                .andExpect(status().isCreated())
                .andExpect(content().json(list(VABB_ITEM, VOMM_ITEM), JsonCompareMode.STRICT));

        Map<String, Object> vabb = row("VABB");
        assertEquals("Chhatrapati Shivaji Maharaj International Airport", vabb.get("name"));
        assertEquals("Mumbai", vabb.get("city"));
        assertEquals("Maharashtra", vabb.get("state"));
        assertEquals("India", vabb.get("country"));
        assertEquals(true, vabb.get("is_operational"));
        Map<String, Object> vomm = row("VOMM");
        assertEquals("Chennai International Airport", vomm.get("name"));
        assertEquals("Chennai", vomm.get("city"));
        assertEquals("Tamil Nadu", vomm.get("state"));
        assertEquals("India", vomm.get("country"));
        assertEquals(true, vomm.get("is_operational"));

        expectSearch("Mumbai", list(VABB_ITEM));
    }

    @Test
    void bulkAdd_missingState_isValid() throws Exception {
        doPost(list(item("VABB", "Airport A", "Mumbai", null, "India"),
                "{\"icao\":\"VOMM\",\"airportName\":\"Airport B\",\"city\":\"Chennai\",\"state\":null,\"country\":\"India\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$[0].state").value((Object) null))
                .andExpect(jsonPath("$[1].state").value((Object) null));
        assertNull(row("VABB").get("state"));
        assertNull(row("VOMM").get("state"));
    }

    @Test
    void bulkAdd_normalisesTextAndIcao() throws Exception {
        String body = """
                [
                  { "icao": " vidp ", "airportName": "  indira   gandhi international airport ", "city": "new    delhi", "state": "delhi", "country": "india" },
                  { "icao": "klas", "airportName": "harry reid INTERNATIONAL airport (LAS)", "city": "las vegas", "state": "nevada", "country": "USA" }
                ]""";
        String expected = """
                [
                  { "icao": "VIDP", "airportName": "Indira Gandhi International Airport", "city": "New Delhi", "state": "Delhi", "country": "India" },
                  { "icao": "KLAS", "airportName": "Harry Reid INTERNATIONAL Airport (LAS)", "city": "Las Vegas", "state": "Nevada", "country": "USA" }
                ]""";
        doPost(body).andExpect(status().isCreated()).andExpect(content().json(expected, JsonCompareMode.STRICT));

        Map<String, Object> vidp = row("VIDP");
        assertEquals("VIDP", vidp.get("id"));
        assertEquals("Indira Gandhi International Airport", vidp.get("name"));
        assertEquals("New Delhi", vidp.get("city"));
        assertEquals("Delhi", vidp.get("state"));
        assertEquals("India", vidp.get("country"));
        Map<String, Object> klas = row("KLAS");
        assertEquals("KLAS", klas.get("id"));
        assertEquals("Harry Reid INTERNATIONAL Airport (LAS)", klas.get("name"));
        assertEquals("Las Vegas", klas.get("city"));
        assertEquals("Nevada", klas.get("state"));
        assertEquals("USA", klas.get("country"));
    }

    @Test
    void bulkAdd_existingOrRepeatedIcao_returns409_savesNothing() throws Exception {
        String vabb = item("VABB", "Airport A", "Mumbai", "Maharashtra", "India");
        String vobl = item("vobl", "Airport B", "Bengaluru", "Karnataka", "India");
        String egll = item("egll", "Airport C", "London", "England", "United Kingdom");
        String vabbLower = item("vabb", "Airport D", "Mumbai", "Maharashtra", "India");

        expectProblem(doPost(list(vabb, vobl)), 409, "Conflict", "Airports already exist: VOBL", "/admin/airports");
        assertNull(row("VABB"));

        expectProblem(doPost(list(vabb, vobl, egll)), 409, "Conflict",
                "Airports already exist: EGLL, VOBL", "/admin/airports");
        assertNull(row("VABB"));

        expectProblem(doPost(list(vabb, vabbLower)), 409, "Conflict", "Airports already exist: VABB", "/admin/airports");
        assertNull(row("VABB"));
        // The stored airports are untouched.
        assertEquals("Kempegowda International Airport", row("VOBL").get("name"));
        assertEquals(0L, version("VOBL"));
    }

    static Stream<Arguments> invalidBatches() {
        String valid = item("VABB", "Airport A", "Mumbai", "Maharashtra", "India");
        List<String> hundredAndOne = new ArrayList<>();
        List<String> hundredAndOneIds = new ArrayList<>();
        for (int i = 0; i < 101; i++) {
            String icao = "QZ" + (char) ('A' + i / 26) + (char) ('A' + i % 26);
            hundredAndOneIds.add(icao);
            hundredAndOne.add(item(icao, "Airport", "City", null, "Country"));
        }
        return Stream.of(
                Arguments.of("empty list", "[]", List.of("VABB"), null),
                Arguments.of("only item is null", "[null]", List.of("VABB"), null),
                Arguments.of("one item is null", "[" + valid + ",null]", List.of("VABB"), null),
                Arguments.of("icao too short", list(item("VAB", "A", "Mumbai", null, "India")), List.of("VAB"), null),
                Arguments.of("icao with digit", list(item("VA1B", "A", "Mumbai", null, "India")), List.of("VA1B"), null),
                Arguments.of("blank city", list(valid, item("VOMM", "A", "   ", null, "India")), List.of("VABB", "VOMM"), null),
                Arguments.of("missing airportName", list(valid, item("VOMM", null, "Chennai", null, "India")),
                        List.of("VABB", "VOMM"), null),
                Arguments.of("missing country", list(valid, item("VOMM", "A", "Chennai", null, null)),
                        List.of("VABB", "VOMM"), null),
                Arguments.of("city of 65 characters", list(valid, item("VOMM", "A", "x".repeat(65), null, "India")),
                        List.of("VABB", "VOMM"), null),
                Arguments.of("101 items", "[" + String.join(",", hundredAndOne) + "]", hundredAndOneIds,
                        "Batch has 101 airports; the limit is 100"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidBatches")
    void bulkAdd_invalidItem_returns400_savesNothing(String name, String body, List<String> ids, String detail)
            throws Exception {
        try {
            ResultActions result = doPost(body).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value(400))
                    .andExpect(jsonPath("$.title").value("Bad Request"))
                    .andExpect(jsonPath("$.instance").value("/admin/airports"));
            if (detail != null) {
                result.andExpect(jsonPath("$.detail").value(detail));
            } else {
                result.andExpect(jsonPath("$.detail").isNotEmpty());
            }
            assertEquals(0, AirportTestData.countOf(jdbc, ids), "nothing may be saved");
        } finally {
            AirportTestData.deleteIds(jdbc, ids);
        }
    }

    // ---------- update ----------

    @Test
    void update_normalisesDetails_keepsOperationalFlag() throws Exception {
        doDelete("EGLC", etagOf("EGLC")).andExpect(status().isOk());
        String body = """
                { "airportName": "london city   airport", "city": "london", "state": "england", "country": "united kingdom" }""";
        ResultActions put = doPut("EGLC", etagOf("EGLC"), body).andExpect(status().isOk())
                .andExpect(content().json(EGLC_JSON, JsonCompareMode.STRICT));
        Map<String, Object> r = row("EGLC");
        assertEquals("London City Airport", r.get("name"));
        assertEquals("London", r.get("city"));
        assertEquals("England", r.get("state"));
        assertEquals("United Kingdom", r.get("country"));
        assertFalse(operational("EGLC"));

        // "isOperational": true is ignored.
        String withFlag = """
                { "airportName": "London City Airport Two", "city": "London", "state": "England", "country": "United Kingdom", "isOperational": true }""";
        doPut("EGLC", etagHeader(put), withFlag).andExpect(status().isOk());
        assertEquals("London City Airport Two", row("EGLC").get("name"));
        assertFalse(operational("EGLC"));
    }

    @Test
    void update_invalidBody_returns400() throws Exception {
        String emptyCity = """
                { "airportName": "Kempegowda International Airport", "city": "", "state": "Karnataka", "country": "India" }""";
        String noName = """
                { "city": "Bengaluru", "state": "Karnataka", "country": "India" }""";
        for (String body : List.of(emptyCity, noName)) {
            doPut("VOBL", etagOf("VOBL"), body).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value(400))
                    .andExpect(jsonPath("$.title").value("Bad Request"))
                    .andExpect(jsonPath("$.instance").value("/admin/airports/VOBL"));
            Map<String, Object> r = row("VOBL");
            assertEquals("Kempegowda International Airport", r.get("name"));
            assertEquals("Bengaluru", r.get("city"));
            assertEquals("Karnataka", r.get("state"));
            assertEquals("India", r.get("country"));
            assertEquals(0L, version("VOBL"));
        }
    }

    @Test
    void update_withoutState_clearsState() throws Exception {
        List<String> bodies = List.of(
                """
                { "airportName": "Kempegowda International Airport", "city": "Bengaluru", "country": "India" }""",
                """
                { "airportName": "Kempegowda International Airport", "city": "Bengaluru", "state": null, "country": "India" }""",
                """
                { "airportName": "Kempegowda International Airport", "city": "Bengaluru", "state": "   ", "country": "India" }""");
        String expected = """
                { "icao": "VOBL", "airportName": "Kempegowda International Airport", "city": "Bengaluru", "state": null, "country": "India" }""";
        for (String body : bodies) {
            AirportTestData.cleanUp(jdbc);
            AirportTestData.seed(repo);
            assertEquals("Karnataka", row("VOBL").get("state"));
            doPut("VOBL", etagOf("VOBL"), body).andExpect(status().isOk())
                    .andExpect(content().json(expected, JsonCompareMode.STRICT));
            assertNull(row("VOBL").get("state"), "state must be NULL after: " + body);
        }
    }

    // ---------- unknown or malformed ICAO ----------

    @Test
    void adminCalls_unknownIcao_return404() throws Exception {
        String detail = "Airport ZZZZ not found";
        expectProblem(mvc.perform(get("/admin/airports/ZZZZ")), 404, "Not Found", detail, "/admin/airports/ZZZZ");
        expectProblem(doPut("ZZZZ", "\"anything\"", VALID_UPDATE), 404, "Not Found", detail, "/admin/airports/ZZZZ");
        expectProblem(doSwitchOn("ZZZZ", "\"anything\""), 404, "Not Found", detail, "/admin/airports/ZZZZ/operational");
        expectProblem(doDelete("ZZZZ", "\"anything\""), 404, "Not Found", detail, "/admin/airports/ZZZZ");
    }

    @Test
    void adminCalls_malformedIcao_return400() throws Exception {
        expectProblem(doDelete("VOB", "\"x\""), 400, "Bad Request", "ICAO must be 4 letters: VOB",
                "/admin/airports/VOB");
        expectProblem(doSwitchOn("12AB", "\"x\""), 400, "Bad Request", "ICAO must be 4 letters: 12AB",
                "/admin/airports/12AB/operational");
        expectProblem(doPut("VOB", "\"x\"", VALID_UPDATE), 400, "Bad Request", "ICAO must be 4 letters: VOB",
                "/admin/airports/VOB");
        expectProblem(mvc.perform(get("/admin/airports/{icao}", "VOB")), 400, "Bad Request",
                "ICAO must be 4 letters: VOB", "/admin/airports/VOB");
        // 400 for the path wins over 428 for the missing If-Match.
        expectProblem(doDelete("VOB", null), 400, "Bad Request", "ICAO must be 4 letters: VOB", "/admin/airports/VOB");
    }

    @Test
    void icao_nonAsciiOrInnerSpace_returns400_nbspAroundIsTrimmed() throws Exception {
        String etag = etagOf("VOBL");
        for (String bad : List.of("aßb", "ıstn", "VO" + NBSP + "BL")) {
            doDelete(bad, etag).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value(400))
                    .andExpect(jsonPath("$.title").value("Bad Request"))
                    .andExpect(jsonPath("$.detail").value("ICAO must be 4 letters: " + bad));
            doSwitchOn(bad, etag).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.detail").value("ICAO must be 4 letters: " + bad));
            doPut(bad, etag, VALID_UPDATE).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.detail").value("ICAO must be 4 letters: " + bad));
        }
        // Malformed ICAO with NBSP around it: 400, and the detail shows the value after trimming.
        mvc.perform(delete("/admin/airports/{icao}", NBSP + "aßb" + NBSP).header("If-Match", etag))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("ICAO must be 4 letters: aßb"));
        // Nothing was changed.
        assertTrue(operational("VOBL"));
        assertEquals(0L, version("VOBL"));
        assertEquals(0, AirportTestData.countOf(jdbc, List.of("ASSB", "ISTN")));

        // Same ICAOs in a POST body: 400 for the whole batch, nothing saved (VABB is valid but must not be saved).
        for (String bad : List.of("aßb", "ıstn", "VO" + NBSP + "BL")) {
            doPost(list(VABB_ITEM, item(bad, "A", "City", null, "Country")))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.title").value("Bad Request"));
            assertNull(row("VABB"));
            assertEquals(0, AirportTestData.countOf(jdbc, List.of("ASSB", "ISTN")));
        }

        // NBSP before and after is trimmed and accepted.
        doDelete(NBSP + "vobl" + NBSP, etag).andExpect(status().isOk());
        assertFalse(operational("VOBL"));
    }

    // ---------- optimistic locking ----------

    @Test
    void version_isNeverSentOrRead() throws Exception {
        String vobl = """
                { "icao": "VOBL", "airportName": "Kempegowda International Airport", "city": "Bengaluru", "state": "Karnataka", "country": "India" }""";
        // Strict compare: exactly the 5 fields, no version, no operational.
        mvc.perform(get("/airports").param("city", "Bengaluru")).andExpect(status().isOk())
                .andExpect(content().json(list(vobl), JsonCompareMode.STRICT));
        mvc.perform(get("/admin/airports/VOBL")).andExpect(status().isOk())
                .andExpect(content().json(vobl, JsonCompareMode.STRICT));

        // POST item with "version": 99 is accepted, the field is ignored.
        String withVersion = "{\"icao\":\"VABB\",\"airportName\":\"Airport A\",\"city\":\"Mumbai\","
                + "\"state\":\"Maharashtra\",\"country\":\"India\",\"version\":99}";
        doPost("[" + withVersion + "]").andExpect(status().isCreated())
                .andExpect(content().json(list(item("VABB", "Airport A", "Mumbai", "Maharashtra", "India")),
                        JsonCompareMode.STRICT));
        assertNotEquals(99L, version("VABB"));
        assertEquals(0L, version("VABB"));

        // PUT body with "version": 99 is accepted, the field is ignored.
        String putWithVersion = "{\"airportName\":\"Renamed Airport\",\"city\":\"Bengaluru\","
                + "\"state\":\"Karnataka\",\"country\":\"India\",\"version\":99}";
        doPut("VOBL", etagOf("VOBL"), putWithVersion).andExpect(status().isOk())
                .andExpect(content().json("{\"icao\":\"VOBL\",\"airportName\":\"Renamed Airport\",\"city\":\"Bengaluru\","
                        + "\"state\":\"Karnataka\",\"country\":\"India\"}", JsonCompareMode.STRICT));
        assertEquals(1L, version("VOBL"));
    }

    @Test
    void version_bumpsOnRealChangeOnly() throws Exception {
        for (String id : AirportTestData.SEEDED_IDS) {
            assertEquals(0L, version(id), id + " starts at version 0");
        }

        doPost(list(VABB_ITEM)).andExpect(status().isCreated());
        assertEquals(0L, version("VABB"));

        String rename = "{\"airportName\":\"Brand New Name\",\"city\":\"Bengaluru\",\"state\":\"Karnataka\",\"country\":\"India\"}";
        doPut("VOBL", etagOf("VOBL"), rename).andExpect(status().isOk());
        assertEquals(1L, version("VOBL"));
        doPut("VOBL", etagOf("VOBL"), rename).andExpect(status().isOk());
        assertEquals(1L, version("VOBL"));

        ResultActions del = doDelete("EGLC", etagOf("EGLC")).andExpect(status().isOk());
        assertEquals(1L, version("EGLC"));
        doDelete("EGLC", etagHeader(del)).andExpect(status().isOk());
        assertEquals(1L, version("EGLC"));

        doSwitchOn("EGLL", etagOf("EGLL")).andExpect(status().isNoContent());
        assertEquals(0L, version("EGLL"));
    }

    @Test
    void getOne_returnsAirportAndEtag() throws Exception {
        doDelete("EGLC", etagOf("EGLC")).andExpect(status().isOk());
        assertFalse(operational("EGLC"));

        ResultActions first = mvc.perform(get("/admin/airports/{icao}", "eglc")).andExpect(status().isOk())
                .andExpect(content().json(EGLC_JSON, JsonCompareMode.STRICT))
                .andExpect(header().string(HttpHeaders.ETAG, org.hamcrest.Matchers.matchesPattern("^\"[^\"]+\"$")));
        String etag = etagHeader(first);
        mvc.perform(get("/admin/airports/{icao}", "eglc")).andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ETAG, etag));

        expectProblem(mvc.perform(get("/admin/airports/VOB")), 400, "Bad Request", "ICAO must be 4 letters: VOB",
                "/admin/airports/VOB");
    }

    static Stream<Arguments> changesWithoutIfMatch() {
        List<Arguments> out = new ArrayList<>();
        for (String kind : List.of("PUT", "OPERATIONAL", "DELETE")) {
            out.add(Arguments.of(kind, null));
            out.add(Arguments.of(kind, "  "));
            out.add(Arguments.of(kind, ""));
        }
        return out.stream();
    }

    @ParameterizedTest(name = "{0} with If-Match [{1}]")
    @MethodSource("changesWithoutIfMatch")
    void adminChange_withoutIfMatch_returns428(String kind, String ifMatch) throws Exception {
        Map<String, Object> before = row("EGLC");
        String path = "OPERATIONAL".equals(kind) ? "/admin/airports/EGLC/operational" : "/admin/airports/EGLC";
        expectProblem(change(kind, "EGLC", ifMatch), 428, "Precondition Required",
                "If-Match header is required", path);
        assertEquals(before, row("EGLC"));
        assertEquals(0L, version("EGLC"));
        // 428 wins over 404.
        expectProblem(change(kind, "ZZZZ", ifMatch), 428, "Precondition Required",
                "If-Match header is required", path.replace("EGLC", "ZZZZ"));
    }

    @Test
    void adminChange_staleOrWrongEtag_returns412_changesNothing() throws Exception {
        String detail = "Airport EGLC was changed by another request. Reload it and try again.";
        String t1 = etagOf("EGLC");                         // admin A loads the form
        String bName = "{\"airportName\":\"Admin B Airport\",\"city\":\"London\",\"state\":\"England\","
                + "\"country\":\"United Kingdom\"}";
        doPut("EGLC", t1, bName).andExpect(status().isOk());   // admin B saves with T1
        String aName = "{\"airportName\":\"Admin A Airport\",\"city\":\"London\",\"state\":\"England\","
                + "\"country\":\"United Kingdom\"}";

        expectProblem(doPut("EGLC", t1, aName), 412, "Precondition Failed", detail, "/admin/airports/EGLC");
        assertEquals("Admin B Airport", row("EGLC").get("name"));
        assertEquals(1L, version("EGLC"));

        expectProblem(doDelete("EGLC", t1), 412, "Precondition Failed", detail, "/admin/airports/EGLC");
        expectProblem(doSwitchOn("EGLC", t1), 412, "Precondition Failed", detail, "/admin/airports/EGLC/operational");
        assertTrue(operational("EGLC"));
        assertEquals("Admin B Airport", row("EGLC").get("name"));
        assertEquals(1L, version("EGLC"));

        // Other wrong If-Match values, on each kind of change.
        String current = etagOf("EGLC");
        String unquoted = current.substring(1, current.length() - 1);
        List<String> wrong = List.of("*", "\"not-a-real-token\"", etagOf("VOBL"), unquoted,
                "W/" + current, current + ", " + current);
        for (String value : wrong) {
            for (String kind : List.of("PUT", "OPERATIONAL", "DELETE")) {
                String path = "OPERATIONAL".equals(kind) ? "/admin/airports/EGLC/operational" : "/admin/airports/EGLC";
                expectProblem(change(kind, "EGLC", value), 412, "Precondition Failed", detail, path);
            }
        }
        assertEquals("Admin B Airport", row("EGLC").get("name"));
        assertTrue(operational("EGLC"));
        assertEquals(1L, version("EGLC"));
        assertEquals(current, etagOf("EGLC"));
    }

    @Test
    void adminChange_returnsNewEtag() throws Exception {
        String t1 = etagOf("EGLC");
        String body = "{\"airportName\":\"New Name\",\"city\":\"London\",\"state\":\"England\","
                + "\"country\":\"United Kingdom\"}";
        ResultActions put = doPut("EGLC", t1, body).andExpect(status().isOk());
        String t2 = etagHeader(put);
        assertNotNull(t2);
        assertNotEquals(t1, t2);
        assertEquals(t2, etagOf("EGLC"));

        ResultActions del = doDelete("EGLC", t2).andExpect(status().isOk());
        String t3 = etagHeader(del);
        assertNotNull(t3);
        assertNotEquals(t2, t3);
        assertEquals(t3, etagOf("EGLC"));

        ResultActions on = doSwitchOn("EGLC", t3).andExpect(status().isNoContent());
        String t4 = etagHeader(on);
        assertNotNull(t4);
        assertNotEquals(t3, t4);
        assertEquals(t4, etagOf("EGLC"));
    }
}
