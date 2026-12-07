package com.nr.ams.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.nr.ams.config.AirportProperties;
import com.nr.ams.dto.AirportCreateRequest;
import com.nr.ams.entity.Airport;
import com.nr.ams.repository.AirportInfoRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

class AirportInfoServiceTest {

    private final AirportInfoRepository repo = mock(AirportInfoRepository.class);
    private final AirportInfoService service = new AirportInfoService(repo, new AirportProperties(2));

    private static AirportCreateRequest req(String icao) {
        return new AirportCreateRequest(icao, "A", "C", null, "K");
    }

    @Test
    void search_blankCity_skipsRepository() {
        assertTrue(service.search("  ", "x", "y").isEmpty());
        assertTrue(service.search(null, null, null).isEmpty());
        verifyNoInteractions(repo);
    }

    @Test
    void search_passesLowerCaseKeys_blankStateBecomesNull() {
        when(repo.search("london", null, "united kingdom")).thenReturn(List.of());
        service.search(" LONDON ", "  ", "United   Kingdom");
        verify(repo).search("london", null, "united kingdom");
    }

    @Test
    void path_icaoIsUpperCased() {
        Airport a = new Airport("VOBL", "n", "c", null, "k");
        when(repo.findById("VOBL")).thenReturn(Optional.of(a));
        service.setOperational(" vobl ", false);
        assertEquals(false, a.isOperational());
    }

    @Test
    void path_malformedIcao_throws() {
        assertThrows(InvalidIcaoException.class, () -> service.setOperational("VOB", true));
        assertThrows(InvalidIcaoException.class, () -> service.setOperational("12AB", true));
        verifyNoInteractions(repo);
    }

    @Test
    void path_unknownIcao_throwsNotFound() {
        when(repo.findById("ZZZZ")).thenReturn(Optional.empty());
        assertThrows(AirportNotFoundException.class, () -> service.setOperational("zzzz", true));
    }

    @Test
    void addAll_overLimit_throwsAndSavesNothing() {
        var e = assertThrows(BatchTooLargeException.class,
                () -> service.addAll(List.of(req("AAAA"), req("BBBB"), req("CCCC"))));
        assertEquals("Batch has 3 airports; the limit is 2", e.getMessage());
        verifyNoInteractions(repo);
    }

    @Test
    void addAll_repeatedIcao_throwsConflict() {
        var e = assertThrows(DuplicateAirportException.class, () -> service.addAll(List.of(req("AAAA"), req("AAAA"))));
        assertTrue(e.getMessage().contains("AAAA"));
        verify(repo, never()).saveAllAndFlush(any());
    }

    @Test
    void addAll_existingIcao_throwsConflictNamingIt() {
        when(repo.findAllById(any())).thenReturn(List.of(new Airport("BBBB", "n", "c", null, "k")));
        var e = assertThrows(DuplicateAirportException.class, () -> service.addAll(List.of(req("AAAA"), req("BBBB"))));
        assertEquals("Airports already exist: BBBB", e.getMessage());
        verify(repo, never()).saveAllAndFlush(any());
    }

    @Test
    void addAll_concurrentPrimaryKeyClash_mapsToConflict() {
        when(repo.findAllById(any())).thenReturn(List.of());
        when(repo.saveAllAndFlush(any())).thenThrow(new DataIntegrityViolationException("pk"));
        assertThrows(DuplicateAirportException.class, () -> service.addAll(List.of(req("AAAA"))));
    }

    @Test
    void addAll_valid_savesOperationalAirports() {
        when(repo.findAllById(any())).thenReturn(List.of());
        when(repo.saveAllAndFlush(any())).thenAnswer(i -> i.getArgument(0));
        var out = service.addAll(List.of(req("aaaa"), req("BBBB")));
        assertEquals(List.of("AAAA", "BBBB"), out.stream().map(r -> r.icao()).toList());
    }
}
