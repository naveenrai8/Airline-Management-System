package com.nr.ams.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.nr.ams.dto.AirportResponse;
import com.nr.ams.dto.AirportResult;
import com.nr.ams.dto.AirportUpdateRequest;
import com.nr.ams.service.AirportChangedException;
import com.nr.ams.service.AirportInfoService;
import com.nr.ams.service.IfMatchRequiredException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@WebMvcTest(AirportAdminController.class)
class AirportAdminControllerTest {

    private static final String BODY = """
            { "airportName": "London City Airport", "city": "London", "state": "England", "country": "United Kingdom" }""";
    private static final String EGLC_JSON = """
            { "icao": "EGLC", "airportName": "London City Airport", "city": "London", "state": "England", "country": "United Kingdom" }""";
    private static final AirportResponse EGLC = new AirportResponse("EGLC", "London City Airport", "London",
            "England", "United Kingdom");

    @Autowired MockMvc mvc;
    @MockitoBean AirportInfoService service;

    private static AirportUpdateRequest updateRequest() {
        return new AirportUpdateRequest("London City Airport", "London", "England", "United Kingdom");
    }

    /** kind is PUT, OPERATIONAL or DELETE; the header is sent only when ifMatch is not null. */
    private ResultActions call(String kind, String ifMatch) throws Exception {
        MockHttpServletRequestBuilder req = switch (kind) {
            case "PUT" -> put("/admin/airports/EGLC").contentType(MediaType.APPLICATION_JSON).content(BODY);
            case "OPERATIONAL" -> put("/admin/airports/EGLC/operational");
            default -> delete("/admin/airports/EGLC");
        };
        if (ifMatch != null) {
            req.header(HttpHeaders.IF_MATCH, ifMatch);
        }
        return mvc.perform(req);
    }

    private static String path(String kind) {
        return "OPERATIONAL".equals(kind) ? "/admin/airports/EGLC/operational" : "/admin/airports/EGLC";
    }

    private void stubChangeToThrow(String kind, Throwable t) {
        switch (kind) {
            case "PUT" -> when(service.update(anyString(), any(), any())).thenThrow(t);
            default -> when(service.setOperational(anyString(), anyBoolean(), any())).thenThrow(t);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"PUT", "OPERATIONAL", "DELETE"})
    void airportChanged_returns412ProblemDetail(String kind) throws Exception {
        stubChangeToThrow(kind, new AirportChangedException("EGLC"));
        call(kind, "\"T1\"")
                .andExpect(status().isPreconditionFailed())
                .andExpect(jsonPath("$.status").value(412))
                .andExpect(jsonPath("$.title").value("Precondition Failed"))
                .andExpect(jsonPath("$.detail")
                        .value("Airport EGLC was changed by another request. Reload it and try again."))
                .andExpect(jsonPath("$.instance").value(path(kind)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"PUT", "OPERATIONAL", "DELETE"})
    void ifMatchRequired_returns428ProblemDetail(String kind) throws Exception {
        stubChangeToThrow(kind, new IfMatchRequiredException());
        call(kind, null)
                .andExpect(status().isPreconditionRequired())
                .andExpect(jsonPath("$.status").value(428))
                .andExpect(jsonPath("$.title").value("Precondition Required"))
                .andExpect(jsonPath("$.detail").value("If-Match header is required"))
                .andExpect(jsonPath("$.instance").value(path(kind)));
        // The missing header reaches the service as null (the service decides, so Spring's own 400 never happens).
        switch (kind) {
            case "PUT" -> verify(service).update(eq("EGLC"), isNull(), eq(updateRequest()));
            case "OPERATIONAL" -> verify(service).setOperational(eq("EGLC"), eq(true), isNull());
            default -> verify(service).setOperational(eq("EGLC"), eq(false), isNull());
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"\"tok\"", "*", "W/\"tok\"", "\"a\", \"b\"", "tok"})
    void ifMatchHeader_reachesTheServiceUnchanged(String value) throws Exception {
        when(service.update(anyString(), any(), any())).thenReturn(new AirportResult(EGLC, "\"N\""));
        when(service.setOperational(anyString(), anyBoolean(), any())).thenReturn("\"N\"");

        call("PUT", value).andExpect(status().isOk());
        verify(service).update("EGLC", value, updateRequest());
        call("OPERATIONAL", value).andExpect(status().isNoContent());
        verify(service).setOperational("EGLC", true, value);
        call("DELETE", value).andExpect(status().isOk());
        verify(service).setOperational("EGLC", false, value);
    }

    @Test
    void resultEtag_isSetAsEtagHeader() throws Exception {
        when(service.update("EGLC", "\"T1\"", updateRequest())).thenReturn(new AirportResult(EGLC, "\"T2\""));
        when(service.setOperational("EGLC", true, "\"T2\"")).thenReturn("\"T3\"");
        when(service.setOperational("EGLC", false, "\"T3\"")).thenReturn("\"T4\"");
        when(service.get("EGLC")).thenReturn(new AirportResult(EGLC, "\"T4\""));

        call("PUT", "\"T1\"").andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ETAG, "\"T2\""))
                .andExpect(content().json(EGLC_JSON, JsonCompareMode.STRICT));
        call("OPERATIONAL", "\"T2\"").andExpect(status().isNoContent())
                .andExpect(header().string(HttpHeaders.ETAG, "\"T3\""))
                .andExpect(content().string(""));
        call("DELETE", "\"T3\"").andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ETAG, "\"T4\""))
                .andExpect(content().string(""));
        mvc.perform(get("/admin/airports/EGLC")).andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ETAG, "\"T4\""))
                .andExpect(content().json(EGLC_JSON, JsonCompareMode.STRICT));
    }

    @Test
    void postBody_withNullItemOrEmptyList_returns400_withoutCallingTheService() throws Exception {
        String valid = "{\"icao\":\"VABB\",\"airportName\":\"A\",\"city\":\"Mumbai\",\"country\":\"India\"}";
        for (String body : new String[] {"[]", "[null]", "[" + valid + ",null]"}) {
            mvc.perform(post("/admin/airports").contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value(400))
                    .andExpect(jsonPath("$.title").value("Bad Request"));
        }
        verifyNoInteractions(service);
    }

    @Test
    void getOne_unknownOrMalformedIcao_mapsToProblemDetail() throws Exception {
        when(service.get("ZZZZ")).thenThrow(new com.nr.ams.service.AirportNotFoundException("ZZZZ"));
        when(service.get("VOB")).thenThrow(new com.nr.ams.service.InvalidIcaoException("VOB"));
        mvc.perform(get("/admin/airports/ZZZZ")).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Airport ZZZZ not found"));
        mvc.perform(get("/admin/airports/VOB")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("ICAO must be 4 letters: VOB"));
        verify(service, never()).update(any(), any(), any());
    }
}
