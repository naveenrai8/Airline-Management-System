package com.nr.ams.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.nr.ams.TestcontainersConfiguration;
import com.nr.ams.repository.AirportInfoRepository;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class AirportControllerIntegrationTest {

    private static final String CYXU = """
            { "icao": "CYXU", "airportName": "London International Airport", "city": "London", "state": "Ontario", "country": "Canada" }""";
    private static final String EGLL = """
            { "icao": "EGLL", "airportName": "Heathrow Airport", "city": "London", "state": "England", "country": "United Kingdom" }""";
    private static final String EGLC = """
            { "icao": "EGLC", "airportName": "London City Airport", "city": "London", "state": "England", "country": "United Kingdom" }""";
    private static final String VOBL = """
            { "icao": "VOBL", "airportName": "Kempegowda International Airport", "city": "Bengaluru", "state": "Karnataka", "country": "India" }""";
    private static final String LTFM = """
            { "icao": "LTFM", "airportName": "İstanbul Airport", "city": "İstanbul", "state": null, "country": "Türkiye" }""";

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

    private static String list(String... items) {
        return "[" + String.join(",", items) + "]";
    }

    /** Sends only the parameters that are not null; values go through .param so spaces and NBSP stay as typed. */
    private ResultActions search(String city, String state, String country) throws Exception {
        MockHttpServletRequestBuilder req = get("/airports");
        if (city != null) {
            req.param("city", city);
        }
        if (state != null) {
            req.param("state", state);
        }
        if (country != null) {
            req.param("country", country);
        }
        return mvc.perform(req);
    }

    private void expectBody(ResultActions result, String expectedJson) throws Exception {
        result.andExpect(status().isOk()).andExpect(content().json(expectedJson, JsonCompareMode.STRICT));
    }

    @Test
    void searchByCity_returnsAllAirportsSorted() throws Exception {
        expectBody(search("London", null, null), list(CYXU, EGLL, EGLC));
    }

    @Test
    void searchByCity_singleAirport() throws Exception {
        expectBody(search("Bengaluru", null, null), list(VOBL));
    }

    @Test
    void searchByCityAndState_narrowsResult() throws Exception {
        expectBody(search("London", "England", null), list(EGLL, EGLC));
        expectBody(search("Bengaluru", "Karnataka", null), list(VOBL));
    }

    @Test
    void searchByCityStateCountry_narrowsResult() throws Exception {
        expectBody(search("London", "Ontario", "Canada"), list(CYXU));
        expectBody(search("Bengaluru", "Karnataka", "India"), list(VOBL));
    }

    @Test
    void search_ignoresCaseAndExtraSpaces_returnsStoredValues() throws Exception {
        // The body shows the values as stored, not in lower case (BR-6).
        expectBody(search("bengaluru", "karnataka", "india"), list(VOBL));
        expectBody(search("LONDON", "ontario", null), list(CYXU));
        expectBody(search("London", null, "United   Kingdom"), list(EGLL, EGLC));
        expectBody(search("London\u00A0", null, null), list(CYXU, EGLL, EGLC));
        // Extra: leading/trailing and inner runs of spaces, tab, and a blank state is "not given".
        expectBody(search("  London ", "  ", null), list(CYXU, EGLL, EGLC));
        expectBody(search("\tLondon\t", "England\u00A0", "United\t \u00A0Kingdom"), list(EGLL, EGLC));
    }

    static Stream<Arguments> noMatchRequests() {
        return Stream.of(
                Arguments.of("Bangalore", null, null),
                Arguments.of("Ben", null, null),
                Arguments.of("Paris", null, null),
                Arguments.of("London", "Karnataka", null),
                Arguments.of("London", null, "India"),
                Arguments.of("Bengaluru", "Karnataka", "Canada"),
                Arguments.of(null, null, null),
                Arguments.of("", null, null),
                Arguments.of("  ", null, null),
                Arguments.of("\u00A0", null, null));
    }

    @ParameterizedTest
    @MethodSource("noMatchRequests")
    void search_noMatch_returnsEmptyList(String city, String state, String country) throws Exception {
        expectBody(search(city, state, country), "[]");
    }

    @Test
    void search_nonAsciiCity_matchesLikeTheDatabase() throws Exception {
        expectBody(search("İstanbul", null, null), list(LTFM));
    }
}
