package com.nr.ams.controller;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.nr.ams.repository.AirportInfoRepository;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = "ams.airport.bulk-max-size=2")
@AutoConfigureMockMvc
class AirportAdminBatchLimitIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired AirportInfoRepository repo;

    @BeforeEach
    @AfterEach
    void cleanUp() {
        repo.deleteAllById(List.of("VABB", "VOMM", "VIDP"));
    }

    private static String item(String icao) {
        return "{\"icao\":\"" + icao + "\",\"airportName\":\"A\",\"city\":\"C\",\"country\":\"K\"}";
    }

    @Test
    void bulkAdd_overConfiguredLimit_returns400() throws Exception {
        mvc.perform(post("/admin/airports").contentType(MediaType.APPLICATION_JSON)
                        .content("[" + item("VABB") + "," + item("VOMM") + "," + item("VIDP") + "]"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Batch has 3 airports; the limit is 2"));
        assertFalse(repo.existsById("VABB"));
        mvc.perform(post("/admin/airports").contentType(MediaType.APPLICATION_JSON)
                        .content("[" + item("VABB") + "," + item("VOMM") + "]"))
                .andExpect(status().isCreated());
        assertTrue(repo.existsById("VOMM"));
    }
}
