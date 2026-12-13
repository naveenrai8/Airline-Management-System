package com.nr.ams.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.nr.ams.TestcontainersConfiguration;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = "ams.airport.bulk-max-size=2")
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class AirportAdminBatchLimitIntegrationTest {

    private static final List<String> OWN_IDS = List.of("VABB", "VOMM", "VIDP");

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;

    @BeforeEach
    @AfterEach
    void cleanUp() {
        AirportTestData.deleteIds(jdbc, OWN_IDS);
    }

    private static String item(String icao) {
        return "{\"icao\":\"" + icao + "\",\"airportName\":\"A\",\"city\":\"C\",\"state\":null,\"country\":\"K\"}";
    }

    @Test
    void bulkAdd_overConfiguredLimit_returns400() throws Exception {
        mvc.perform(post("/admin/airports").contentType(MediaType.APPLICATION_JSON)
                        .content("[" + item("VABB") + "," + item("VOMM") + "," + item("VIDP") + "]"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.title").value("Bad Request"))
                .andExpect(jsonPath("$.detail").value("Batch has 3 airports; the limit is 2"));
        assertEquals(0, AirportTestData.countOf(jdbc, OWN_IDS));

        mvc.perform(post("/admin/airports").contentType(MediaType.APPLICATION_JSON)
                        .content("[" + item("VABB") + "," + item("VOMM") + "]"))
                .andExpect(status().isCreated())
                .andExpect(content().json("[" + item("VABB") + "," + item("VOMM") + "]", JsonCompareMode.STRICT));
        assertEquals(2, AirportTestData.countOf(jdbc, OWN_IDS));
    }
}
