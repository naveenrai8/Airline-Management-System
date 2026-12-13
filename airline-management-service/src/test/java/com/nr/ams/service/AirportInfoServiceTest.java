package com.nr.ams.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;

import com.nr.ams.config.AirportProperties;
import com.nr.ams.dto.AirportCreateRequest;
import com.nr.ams.dto.AirportResponse;
import com.nr.ams.dto.AirportResult;
import com.nr.ams.dto.AirportUpdateRequest;
import com.nr.ams.entity.Airport;
import com.nr.ams.repository.AirportInfoRepository;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

class AirportInfoServiceTest {

    private static final String NBSP = "\u00A0";
    private static final String CHANGED = "Airport VOBL was changed by another request. Reload it and try again.";

    private final AirportInfoRepository repo = mock(AirportInfoRepository.class);
    private final AirportProperties props = new AirportProperties(2, "unit-test-secret");
    private final AirportEtags etags = new AirportEtags(props);
    private final AirportInfoService service = new AirportInfoService(repo, props, etags);

    @Test
    void nbspConstant_isReallyU00A0() {
        assertEquals(1, NBSP.length());
        assertEquals(0xA0, NBSP.charAt(0));
    }

    private static AirportCreateRequest req(String icao) {
        return new AirportCreateRequest(icao, "A", "C", null, "K");
    }

    private static AirportUpdateRequest update() {
        return new AirportUpdateRequest("New Name", "Bengaluru", "Karnataka", "India");
    }

    private static Airport vobl() {
        return new Airport("VOBL", "Kempegowda International Airport", "Bengaluru", "Karnataka", "India");
    }

    private String voblEtag() {
        return etags.of("VOBL", 0);
    }

    // ---------- search (BR-2) ----------

    @Test
    void search_blankCity_skipsRepository() {
        assertTrue(service.search("  ", "x", "y").isEmpty());
        assertTrue(service.search(NBSP, "x", "y").isEmpty());
        assertTrue(service.search("", null, null).isEmpty());
        assertTrue(service.search(null, null, null).isEmpty());
        verifyNoInteractions(repo);
    }

    @Test
    void search_passesTrimmedAndCollapsedValues_notLowerCased_blankStateBecomesNull() {
        when(repo.search("LONDON", null, "United Kingdom")).thenReturn(List.of());
        service.search(" LONDON ", "  ", "United   Kingdom");
        verify(repo).search("LONDON", null, "United Kingdom");
    }

    @Test
    void search_nbspIsWhiteSpace_andNonAsciiIsPassedAsTyped() {
        service.search("London" + NBSP, NBSP, "United" + NBSP + " Kingdom");
        verify(repo).search("London", null, "United Kingdom");
        service.search("İstanbul", null, null);
        verify(repo).search("İstanbul", null, null);
    }

    @Test
    void search_mapsEntitiesToResponses() {
        when(repo.search("Bengaluru", null, null)).thenReturn(List.of(vobl()));
        assertEquals(List.of(new AirportResponse("VOBL", "Kempegowda International Airport", "Bengaluru",
                "Karnataka", "India")), service.search("Bengaluru", null, null));
    }

    // ---------- path ICAO (BR-7) ----------

    @Test
    void path_icaoIsTrimmedAndUpperCased() {
        Airport a = vobl();
        when(repo.findById("VOBL")).thenReturn(Optional.of(a));
        service.setOperational(" vobl ", false, voblEtag());
        assertFalse(a.isOperational());
        service.setOperational(NBSP + "vobl" + NBSP, true, voblEtag());
        assertTrue(a.isOperational());
        assertEquals("VOBL", service.get("vobl").airport().icao());
    }

    @Test
    void path_malformedIcao_throwsInvalidIcao_beforeAnythingElse() {
        // {input as sent, expected text after trimming} - the expected text is a literal from AC-23.
        String[][] cases = {
                {"VOB", "VOB"}, {"12AB", "12AB"}, {"aßb", "aßb"}, {"ıstn", "ıstn"},
                {"VO" + NBSP + "BL", "VO" + NBSP + "BL"}, {"VOBLX", "VOBLX"}, {"", ""},
                {" VOB ", "VOB"},
                {NBSP + "aßb" + NBSP, "aßb"},
                {"\t12AB ", "12AB"},
        };
        for (String[] c : cases) {
            String bad = c[0];
            var e = assertThrows(InvalidIcaoException.class, () -> service.setOperational(bad, true, null));
            assertEquals("ICAO must be 4 letters: " + c[1], e.getMessage());
            assertThrows(InvalidIcaoException.class, () -> service.get(bad));
            assertThrows(InvalidIcaoException.class, () -> service.update(bad, "\"x\"", update()));
        }
        verifyNoInteractions(repo);
    }

    @Test
    void path_unknownIcao_throwsNotFound() {
        when(repo.findById("ZZZZ")).thenReturn(Optional.empty());
        var e = assertThrows(AirportNotFoundException.class, () -> service.setOperational("zzzz", true, "\"x\""));
        assertEquals("Airport ZZZZ not found", e.getMessage());
        assertThrows(AirportNotFoundException.class, () -> service.get("ZZZZ"));
        assertThrows(AirportNotFoundException.class, () -> service.update("ZZZZ", "\"x\"", update()));
    }

    // ---------- get ----------

    @Test
    void get_returnsAirportAndItsEtag() {
        when(repo.findById("VOBL")).thenReturn(Optional.of(vobl()));
        AirportResult result = service.get("VOBL");
        assertEquals("VOBL", result.airport().icao());
        assertEquals("Kempegowda International Airport", result.airport().airportName());
        assertEquals(voblEtag(), result.etag());
    }

    // ---------- If-Match steps (BR-13) ----------

    @Test
    void change_ifMatchMissingOrBlank_throws428_beforeReadingTheRow() {
        for (String blank : new String[] {null, "", "   ", NBSP}) {
            assertThrows(IfMatchRequiredException.class, () -> service.setOperational("VOBL", false, blank));
            assertThrows(IfMatchRequiredException.class, () -> service.update("VOBL", blank, update()));
        }
        var e = assertThrows(IfMatchRequiredException.class, () -> service.setOperational("ZZZZ", false, null));
        assertEquals("If-Match header is required", e.getMessage());
        verifyNoInteractions(repo);
    }

    @Test
    void change_wrongEtag_throwsAirportChanged_andWritesNothing() {
        Airport a = vobl();
        when(repo.findById("VOBL")).thenReturn(Optional.of(a));
        for (String wrong : List.of("*", "\"not-a-real-token\"", etags.of("VOBL", 5), etags.of("EGLC", 0),
                "W/" + voblEtag(), voblEtag().replace("\"", ""))) {
            var e = assertThrows(AirportChangedException.class, () -> service.setOperational("VOBL", false, wrong));
            assertEquals(CHANGED, e.getMessage());
            assertThrows(AirportChangedException.class, () -> service.update("VOBL", wrong, update()));
        }
        assertTrue(a.isOperational());
        assertEquals("Kempegowda International Airport", a.getName());
        verify(repo, never()).flush();
    }

    @Test
    void update_changesDetails_flushes_returnsAirportAndEtag() {
        Airport a = vobl();
        when(repo.findById("VOBL")).thenReturn(Optional.of(a));
        AirportResult result = service.update("VOBL", voblEtag(), update());
        assertEquals("New Name", a.getName());
        assertEquals("New Name", result.airport().airportName());
        assertEquals(etags.of("VOBL", a.getVersion()), result.etag());
        verify(repo).flush();
    }

    @Test
    void update_neverChangesTheOperationalFlag() {
        Airport a = vobl();
        a.setOperational(false);
        when(repo.findById("VOBL")).thenReturn(Optional.of(a));
        service.update("VOBL", voblEtag(), update());
        assertFalse(a.isOperational());
    }

    @Test
    void setOperational_returnsEtag_andSameEtagWhenNothingChanges() {
        Airport a = vobl();
        when(repo.findById("VOBL")).thenReturn(Optional.of(a));
        String etag = service.setOperational("VOBL", true, voblEtag());   // already on
        assertEquals(voblEtag(), etag);
        assertTrue(a.isOperational());
        String afterOff = service.setOperational("VOBL", false, voblEtag());
        assertFalse(a.isOperational());
        assertEquals(etags.of("VOBL", a.getVersion()), afterOff);
    }

    @Test
    void change_flushLosesTheRace_throwsAirportChangedWithSameDetail() {
        when(repo.findById("VOBL")).thenReturn(Optional.of(vobl()));
        doThrow(new ObjectOptimisticLockingFailureException(Airport.class, "VOBL")).when(repo).flush();
        var e1 = assertThrows(AirportChangedException.class, () -> service.update("VOBL", voblEtag(), update()));
        assertEquals(CHANGED, e1.getMessage());
        var e2 = assertThrows(AirportChangedException.class,
                () -> service.setOperational("VOBL", false, voblEtag()));
        assertEquals(CHANGED, e2.getMessage());
    }

    // ---------- bulk add (BR-8) ----------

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
        assertEquals("Airports already exist: AAAA", e.getMessage());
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
    void addAll_duplicateNames_areSortedAndListedOnce() {
        when(repo.findAllById(any())).thenReturn(List.of(
                new Airport("VOBL", "n", "c", null, "k"), new Airport("EGLL", "n", "c", null, "k")));
        var e = assertThrows(DuplicateAirportException.class,
                () -> service.addAll(List.of(req("VOBL"), req("EGLL"))));
        assertEquals("Airports already exist: EGLL, VOBL", e.getMessage());
    }

    @Test
    void addAll_existingAndRepeated_areAllNamedOnceAndSorted() {
        AirportInfoService big = new AirportInfoService(repo, new AirportProperties(10, "s"), etags);
        when(repo.findAllById(any())).thenReturn(List.of(new Airport("VOBL", "n", "c", null, "k")));
        var e = assertThrows(DuplicateAirportException.class,
                () -> big.addAll(List.of(req("ZZZA"), req("ZZZA"), req("VOBL"), req("AAAA"))));
        assertEquals("Airports already exist: VOBL, ZZZA", e.getMessage());
    }

    @Test
    void addAll_uniqueViolation_sqlState23505_mapsToConflictNamingEveryIcao() {
        when(repo.findAllById(any())).thenReturn(List.of());
        when(repo.saveAllAndFlush(any())).thenThrow(integrityViolation("23505"));
        var e = assertThrows(DuplicateAirportException.class,
                () -> service.addAll(List.of(req("BBBB"), req("AAAA"))));
        assertEquals("Airports already exist: AAAA, BBBB", e.getMessage());
    }

    @Test
    void addAll_otherSqlState_isNotADuplicate() {
        when(repo.findAllById(any())).thenReturn(List.of());
        when(repo.saveAllAndFlush(any())).thenThrow(integrityViolation("23502"));
        assertThrows(DataIntegrityViolationException.class, () -> service.addAll(List.of(req("AAAA"))));
    }

    @Test
    void addAll_noSqlState_isNotADuplicate() {
        when(repo.findAllById(any())).thenReturn(List.of());
        doThrow(new DataIntegrityViolationException("no sql state")).when(repo).saveAllAndFlush(any());
        assertThrows(DataIntegrityViolationException.class, () -> service.addAll(List.of(req("AAAA"))));
    }

    private static DataIntegrityViolationException integrityViolation(String sqlState) {
        return new DataIntegrityViolationException("integrity",
                new ConstraintViolationException("integrity", new SQLException("reason", sqlState), "airport_pkey"));
    }

    @Test
    void addAll_valid_savesAirports() {
        when(repo.findAllById(any())).thenReturn(List.of());
        when(repo.saveAllAndFlush(any())).thenAnswer(i -> i.getArgument(0));
        var out = service.addAll(List.of(req("aaaa"), req("BBBB")));
        assertEquals(List.of("AAAA", "BBBB"), out.stream().map(AirportResponse::icao).toList());
    }
}
