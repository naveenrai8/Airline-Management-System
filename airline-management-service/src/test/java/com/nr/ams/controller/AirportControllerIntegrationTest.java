package com.nr.ams.controller;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.nr.ams.repository.AirportInfoRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class AirportControllerIntegrationTest {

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

    @Test
    void searchByCity_returnsAllAirportsSorted() throws Exception {
        mvc.perform(get("/airports").param("city", "London"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].icao").value(contains("CYXU", "EGLL", "EGLC")))
                .andExpect(jsonPath("$[0].airportName").value("London International Airport"))
                .andExpect(jsonPath("$[0].city").value("London"))
                .andExpect(jsonPath("$[0].state").value("Ontario"))
                .andExpect(jsonPath("$[0].country").value("Canada"))
                .andExpect(jsonPath("$[1].airportName").value("Heathrow Airport"))
                .andExpect(jsonPath("$[2].airportName").value("London City Airport"));
    }

    @Test
    void searchByCity_singleAirport() throws Exception {
        mvc.perform(get("/airports").param("city", "Bengaluru"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].icao").value("VOBL"))
                .andExpect(jsonPath("$[0].airportName").value("Kempegowda International Airport"))
                .andExpect(jsonPath("$[0].city").value("Bengaluru"))
                .andExpect(jsonPath("$[0].state").value("Karnataka"))
                .andExpect(jsonPath("$[0].country").value("India"));
    }

    @Test
    void searchByCityAndState_narrowsResult() throws Exception {
        mvc.perform(get("/airports").param("city", "London").param("state", "England"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].icao").value(contains("EGLL", "EGLC")));
        mvc.perform(get("/airports").param("city", "Bengaluru").param("state", "Karnataka"))
                .andExpect(jsonPath("$[*].icao").value(contains("VOBL")));
    }

    @Test
    void searchByCityStateCountry_narrowsResult() throws Exception {
        mvc.perform(get("/airports").param("city", "London").param("state", "Ontario").param("country", "Canada"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].icao").value(contains("CYXU")));
        mvc.perform(get("/airports").param("city", "Bengaluru").param("state", "Karnataka").param("country", "India"))
                .andExpect(jsonPath("$[*].icao").value(contains("VOBL")));
    }

    @Test
    void search_ignoresCaseAndExtraSpaces_returnsStoredValues() throws Exception {
        mvc.perform(get("/airports").param("city", "bengaluru").param("state", "karnataka").param("country", "india"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].icao").value(contains("VOBL")))
                .andExpect(jsonPath("$[0].city").value("Bengaluru"))
                .andExpect(jsonPath("$[0].state").value("Karnataka"))
                .andExpect(jsonPath("$[0].country").value("India"));
        mvc.perform(get("/airports").param("city", "LONDON").param("state", "ontario"))
                .andExpect(jsonPath("$[*].icao").value(contains("CYXU")));
        mvc.perform(get("/airports").param("city", "London").param("country", "United   Kingdom"))
                .andExpect(jsonPath("$[*].icao").value(contains("EGLL", "EGLC")));
        mvc.perform(get("/airports").param("city", "  London ").param("state", "  "))
                .andExpect(jsonPath("$.length()").value(3));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "/airports?city=Bangalore",
            "/airports?city=Ben",
            "/airports?city=Paris",
            "/airports?city=London&state=Karnataka",
            "/airports?city=London&country=India",
            "/airports?city=Bengaluru&state=Karnataka&country=Canada",
            "/airports",
            "/airports?city=",
            "/airports?city=%20%20"})
    void search_noMatch_returnsEmptyList(String url) throws Exception {
        mvc.perform(get(url))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", empty()));
    }
}
