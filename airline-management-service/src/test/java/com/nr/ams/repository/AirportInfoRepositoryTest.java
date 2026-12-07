package com.nr.ams.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.nr.ams.entity.Airport;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;

/** Runs against the Compose Postgres; each test rolls back, so no rows are left behind. */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class AirportInfoRepositoryTest {

    @Autowired AirportInfoRepository repo;

    private void seed() {
        repo.saveAll(List.of(
                new Airport("VOBL", "Kempegowda International Airport", "Bengaluru", "Karnataka", "India"),
                new Airport("EGLL", "Heathrow Airport", "London", "England", "United Kingdom"),
                new Airport("EGLC", "London City Airport", "London", "England", "United Kingdom"),
                new Airport("CYXU", "London International Airport", "London", "Ontario", "Canada")));
        repo.flush();
    }

    private List<String> ids(List<Airport> l) {
        return l.stream().map(Airport::getId).toList();
    }

    @Test
    void search_wholeValueCaseInsensitive() {
        seed();
        assertEquals(List.of("VOBL"), ids(repo.search("bengaluru", null, null)));
        assertEquals(List.of(), ids(repo.search("lon", null, null)));
    }

    @Test
    void search_nullStateAirportDoesNotMatchGivenState() {
        repo.saveAll(List.of(
                new Airport("AAAA", "A One", "Testville", null, "Testland"),
                new Airport("BBBB", "B Two", "Testville", "North", "Testland")));
        repo.flush();
        assertEquals(List.of("BBBB"), ids(repo.search("testville", "north", null)));
        assertEquals(List.of("BBBB", "AAAA"), ids(repo.search("testville", null, "testland")));
    }

    @Test
    void search_excludesNonOperational() {
        seed();
        Airport a = repo.findById("EGLC").orElseThrow();
        a.setOperational(false);
        repo.flush();
        assertEquals(List.of("CYXU", "EGLL"), ids(repo.search("london", null, null)));
    }

    @Test
    void search_sortedByCountryStateCityNameThenId() {
        seed();
        assertEquals(List.of("CYXU", "EGLL", "EGLC"), ids(repo.search("london", null, null)));
    }

    @Test
    void search_nullStateSortsLastWithinCountry_idIsFinalTieBreak() {
        repo.saveAll(List.of(
                new Airport("ZZZB", "Same", "Testville", null, "Testland"),
                new Airport("ZZZA", "Same", "Testville", null, "Testland"),
                new Airport("ZZZC", "Same", "Testville", "Alpha", "Testland")));
        repo.flush();
        assertEquals(List.of("ZZZC", "ZZZA", "ZZZB"), ids(repo.search("testville", null, null)));
    }

    @Test
    void charIdRoundTripsAsFourCharacters() {
        seed();
        assertEquals("VOBL", repo.findById("VOBL").orElseThrow().getId());
    }
}
