package com.nr.ams.controller;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.contains;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.nr.ams.entity.Airport;
import com.nr.ams.repository.AirportInfoRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class AirportAdminControllerIntegrationTest {

    private static final String VABB = """
            { "icao": "VABB", "airportName": "Chhatrapati Shivaji Maharaj International Airport", "city": "Mumbai", "state": "Maharashtra", "country": "India" }""";
    private static final String VOMM = """
            { "icao": "VOMM", "airportName": "Chennai International Airport", "city": "Chennai", "state": "Tamil Nadu", "country": "India" }""";

    @Autowired MockMvc mvc;
    @Autowired AirportInfoRepository repo;

    @BeforeEach
    void seed() {
        AirportTestData.cleanUp(repo);
        AirportTestData.seed(repo);
    }

    @AfterEach
    void cleanUp() {
        AirportTestData.cleanUp(repo);
    }

    private boolean operational(String icao) {
        return repo.findById(icao).orElseThrow().isOperational();
    }

    private void londonIs(String... icaos) throws Exception {
        mvc.perform(get("/airports").param("city", "London"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].icao").value(contains(icaos)));
    }

    @Test
    void delete_setsNotOperational_keepsRow() throws Exception {
        mvc.perform(delete("/admin/airports/EGLC"))
                .andExpect(status().isOk())
                .andExpect(content().string(""));
        assertFalse(operational("EGLC"));
    }

    @Test
    void deletedAirport_isNotReturnedBySearch() throws Exception {
        mvc.perform(delete("/admin/airports/EGLC")).andExpect(status().isOk());
        londonIs("CYXU", "EGLL");
    }

    @Test
    void setOperational_makesAirportSearchable() throws Exception {
        mvc.perform(delete("/admin/airports/EGLC")).andExpect(status().isOk());
        mvc.perform(put("/admin/airports/EGLC/operational"))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));
        londonIs("CYXU", "EGLL", "EGLC");
    }

    @Test
    void deleteAndSetOperational_areIdempotent() throws Exception {
        mvc.perform(delete("/admin/airports/EGLC")).andExpect(status().isOk());
        mvc.perform(delete("/admin/airports/EGLC")).andExpect(status().isOk()).andExpect(content().string(""));
        assertFalse(operational("EGLC"));
        mvc.perform(put("/admin/airports/EGLL/operational")).andExpect(status().isNoContent());
        assertTrue(operational("EGLL"));
    }

    @Test
    void bulkAdd_savesAllAsOperational() throws Exception {
        mvc.perform(post("/admin/airports").contentType(MediaType.APPLICATION_JSON).content("[" + VABB + "," + VOMM + "]"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$[*].icao").value(contains("VABB", "VOMM")))
                .andExpect(jsonPath("$[0].city").value("Mumbai"))
                .andExpect(jsonPath("$[1].state").value("Tamil Nadu"));
        assertTrue(operational("VABB"));
        assertTrue(operational("VOMM"));
        mvc.perform(get("/airports").param("city", "Mumbai"))
                .andExpect(jsonPath("$[*].icao").value(contains("VABB")));
    }

    @Test
    void bulkAdd_normalisesTextAndIcao() throws Exception {
        String body = """
                [
                  { "icao": " vidp ", "airportName": "  indira   gandhi international airport ", "city": "new    delhi", "state": "delhi", "country": "india" },
                  { "icao": "klas", "airportName": "harry reid INTERNATIONAL airport (LAS)", "city": "las vegas", "state": "nevada", "country": "USA" }
                ]""";
        mvc.perform(post("/admin/airports").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$[0].icao").value("VIDP"))
                .andExpect(jsonPath("$[0].airportName").value("Indira Gandhi International Airport"))
                .andExpect(jsonPath("$[0].city").value("New Delhi"))
                .andExpect(jsonPath("$[0].state").value("Delhi"))
                .andExpect(jsonPath("$[0].country").value("India"))
                .andExpect(jsonPath("$[1].icao").value("KLAS"))
                .andExpect(jsonPath("$[1].airportName").value("Harry Reid INTERNATIONAL Airport (LAS)"))
                .andExpect(jsonPath("$[1].city").value("Las Vegas"))
                .andExpect(jsonPath("$[1].country").value("USA"));
        Airport saved = repo.findById("VIDP").orElseThrow();
        assertEquals("Indira Gandhi International Airport", saved.getName());
        assertEquals("New Delhi", saved.getCity());
        assertEquals("India", saved.getCountry());
        assertEquals("Harry Reid INTERNATIONAL Airport (LAS)", repo.findById("KLAS").orElseThrow().getName());
    }

    @Test
    void bulkAdd_existingOrRepeatedIcao_returns409_savesNothing() throws Exception {
        String existing = VABB + "," + VOMM.replace("VOMM", "vobl");
        mvc.perform(post("/admin/airports").contentType(MediaType.APPLICATION_JSON).content("[" + existing + "]"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.detail").value(containsString("VOBL")));
        assertFalse(repo.existsById("VABB"));
        // existing row must not have been overwritten
        assertEquals("Kempegowda International Airport", repo.findById("VOBL").orElseThrow().getName());

        String repeated = VABB + "," + VABB.replace("VABB", "vabb");
        mvc.perform(post("/admin/airports").contentType(MediaType.APPLICATION_JSON).content("[" + repeated + "]"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(containsString("VABB")));
        assertFalse(repo.existsById("VABB"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "EMPTY",
            "ICAO_SHORT",
            "ICAO_DIGIT",
            "CITY_BLANK",
            "NAME_MISSING",
            "COUNTRY_MISSING",
            "CITY_TOO_LONG",
            "TOO_MANY"})
    void bulkAdd_invalidItem_returns400_savesNothing(String kind) throws Exception {
        String valid = VABB;
        String body = switch (kind) {
            case "EMPTY" -> "[]";
            case "ICAO_SHORT" -> "[" + VOMM.replace("VOMM", "VAB") + "]";
            case "ICAO_DIGIT" -> "[" + VOMM.replace("VOMM", "VA1B") + "]";
            case "CITY_BLANK" -> "[" + valid + "," + VOMM.replace("Chennai\"", "   \"") + "]";
            case "NAME_MISSING" -> "[" + valid + ",{\"icao\":\"VOMM\",\"city\":\"Chennai\",\"country\":\"India\"}]";
            case "COUNTRY_MISSING" -> "[" + valid + ",{\"icao\":\"VOMM\",\"airportName\":\"X\",\"city\":\"Chennai\"}]";
            case "CITY_TOO_LONG" -> "[" + valid + "," + VOMM.replace("Chennai\"", "a".repeat(65) + "\"") + "]";
            case "TOO_MANY" -> {
                StringBuilder sb = new StringBuilder("[");
                for (int i = 0; i < 101; i++) {
                    if (i > 0) {
                        sb.append(',');
                    }
                    String icao = "" + (char) ('A' + i / 26 / 26 % 26) + (char) ('A' + i / 26 % 26) + (char) ('A' + i % 26) + "Z";
                    sb.append("{\"icao\":\"").append(icao).append("\",\"airportName\":\"A\",\"city\":\"C\",\"country\":\"K\"}");
                }
                yield sb.append(']').toString();
            }
            default -> throw new IllegalArgumentException(kind);
        };
        mvc.perform(post("/admin/airports").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.title").value("Bad Request"));
        assertFalse(repo.existsById("VABB"));
        assertFalse(repo.existsById("VOMM"));
        assertEquals(4, repo.count());
    }

    @Test
    void bulkAdd_missingState_isValid() throws Exception {
        String body = "[{\"icao\":\"VABB\",\"airportName\":\"A\",\"city\":\"Mumbai\",\"state\":null,\"country\":\"India\"}]";
        mvc.perform(post("/admin/airports").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated());
        assertNull(repo.findById("VABB").orElseThrow().getState());
    }

    @Test
    void update_normalisesDetails_keepsOperationalFlag() throws Exception {
        mvc.perform(delete("/admin/airports/EGLC")).andExpect(status().isOk());
        String body = """
                { "airportName": "london city   airport", "city": "london", "state": "england", "country": "united kingdom", "isOperational": true }""";
        mvc.perform(put("/admin/airports/EGLC").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.icao").value("EGLC"))
                .andExpect(jsonPath("$.airportName").value("London City Airport"))
                .andExpect(jsonPath("$.city").value("London"))
                .andExpect(jsonPath("$.state").value("England"))
                .andExpect(jsonPath("$.country").value("United Kingdom"));
        assertFalse(operational("EGLC"));
    }

    @Test
    void update_invalidBody_returns400() throws Exception {
        mvc.perform(put("/admin/airports/VOBL").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"airportName\":\"X\",\"city\":\"\",\"country\":\"India\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/admin/airports/VOBL").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"city\":\"Bengaluru\",\"country\":\"India\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
        assertEquals("Kempegowda International Airport", repo.findById("VOBL").orElseThrow().getName());
        assertEquals("Bengaluru", repo.findById("VOBL").orElseThrow().getCity());
    }

    @Test
    void adminCalls_unknownIcao_return404() throws Exception {
        String body = "{\"airportName\":\"X\",\"city\":\"Y\",\"country\":\"Z\"}";
        mvc.perform(put("/admin/airports/ZZZZ").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Not Found"))
                .andExpect(jsonPath("$.detail").value("Airport ZZZZ not found"))
                .andExpect(jsonPath("$.instance").value("/admin/airports/ZZZZ"));
        mvc.perform(put("/admin/airports/ZZZZ/operational"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Airport ZZZZ not found"));
        mvc.perform(delete("/admin/airports/ZZZZ"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Airport ZZZZ not found"));
    }

    @Test
    void adminCalls_malformedIcao_return400() throws Exception {
        mvc.perform(delete("/admin/airports/VOB"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("ICAO must be 4 letters: VOB"));
        mvc.perform(put("/admin/airports/12AB/operational"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("ICAO must be 4 letters: 12AB"));
    }
}
