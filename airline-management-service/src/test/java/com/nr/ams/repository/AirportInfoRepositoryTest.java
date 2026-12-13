package com.nr.ams.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.nr.ams.TestcontainersConfiguration;
import com.nr.ams.entity.Airport;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;

/**
 * Runs against the Testcontainers Postgres. Each test rolls back (it is the repository that is under test, not
 * commits), and the tests only use their own ICAOs.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(TestcontainersConfiguration.class)
class AirportInfoRepositoryTest {

    @Autowired AirportInfoRepository repo;

    private void seed() {
        repo.saveAll(List.of(
                new Airport("VOBL", "Kempegowda International Airport", "Bengaluru", "Karnataka", "India"),
                new Airport("EGLL", "Heathrow Airport", "London", "England", "United Kingdom"),
                new Airport("EGLC", "London City Airport", "London", "England", "United Kingdom"),
                new Airport("CYXU", "London International Airport", "London", "Ontario", "Canada"),
                new Airport("LTFM", "İstanbul Airport", "İstanbul", null, "Türkiye")));
        repo.flush();
    }

    private List<String> ids(List<Airport> l) {
        return l.stream().map(Airport::getId).toList();
    }

    // BR-1: whole value, any case, both sides lower-cased by Postgres.
    @Test
    void search_wholeValueCaseInsensitive() {
        seed();
        assertEquals(List.of("VOBL"), ids(repo.search("bengaluru", null, null)));
        assertEquals(List.of("VOBL"), ids(repo.search("BENGALURU", "KARNATAKA", "India")));
        assertEquals(List.of(), ids(repo.search("lon", null, null)));
        assertEquals(List.of(), ids(repo.search("Bangalore", null, null)));
    }

    @Test
    void search_nonAsciiCase_isComparedByPostgresOnBothSides() {
        seed();
        assertEquals(List.of("LTFM"), ids(repo.search("İstanbul", null, null)));
        assertEquals(List.of("LTFM"), ids(repo.search("İstanbul", null, "türkiye")));
        assertEquals(List.of("LTFM"), ids(repo.search("İSTANBUL", null, null)));
    }

    // BR-3
    @Test
    void search_nullStateAirportDoesNotMatchGivenState() {
        repo.saveAll(List.of(
                new Airport("AAAA", "A One", "Testville", null, "Testland"),
                new Airport("BBBB", "B Two", "Testville", "North", "Testland")));
        repo.flush();
        assertEquals(List.of("BBBB"), ids(repo.search("Testville", "North", null)));
        assertEquals(List.of("BBBB", "AAAA"), ids(repo.search("Testville", null, "Testland")));
    }

    @Test
    void search_givenCountryDoesNotMatchOtherCountry() {
        seed();
        assertEquals(List.of("CYXU"), ids(repo.search("London", null, "Canada")));
        assertEquals(List.of(), ids(repo.search("London", null, "India")));
    }

    // BR-4
    @Test
    void search_excludesNonOperational() {
        seed();
        Airport a = repo.findById("EGLC").orElseThrow();
        a.setOperational(false);
        repo.flush();
        assertEquals(List.of("CYXU", "EGLL"), ids(repo.search("London", null, null)));
    }

    // BR-5
    @Test
    void search_sortedByCountryStateCityNameThenId() {
        seed();
        assertEquals(List.of("CYXU", "EGLL", "EGLC"), ids(repo.search("London", null, null)));
    }

    @Test
    void search_namesThatDifferInCase_comeOutInCaseInsensitiveOrder() {
        // Saved directly, so they skip normalising. Plain ordering would put "Charlie" before "beta".
        repo.saveAll(List.of(
                new Airport("ZZZC", "Charlie Airport", "Testville", "Alpha", "Testland"),
                new Airport("ZZZB", "beta Airport", "Testville", "Alpha", "Testland"),
                new Airport("ZZZA", "Alpha Airport", "Testville", "alpha", "Testland")));
        repo.flush();
        assertEquals(List.of("ZZZA", "ZZZB", "ZZZC"), ids(repo.search("Testville", null, null)));
    }

    @Test
    void search_countryAndStateDifferingInCase_areOrderedIgnoringCase() {
        repo.saveAll(List.of(
                new Airport("ZZZA", "Same", "Testville", "Beta", "testland"),
                new Airport("ZZZB", "Same", "Testville", "alpha", "Testland"),
                new Airport("ZZZC", "Same", "Testville", "Alpha", "Auland")));
        repo.flush();
        assertEquals(List.of("ZZZC", "ZZZB", "ZZZA"), ids(repo.search("Testville", null, null)));
    }

    @Test
    void search_nullStateSortsLastWithinCountry_idIsFinalTieBreak() {
        repo.saveAll(List.of(
                new Airport("ZZZB", "Same", "Testville", null, "Testland"),
                new Airport("ZZZA", "Same", "Testville", null, "Testland"),
                new Airport("ZZZC", "Same", "Testville", "Alpha", "Testland")));
        repo.flush();
        assertEquals(List.of("ZZZC", "ZZZA", "ZZZB"), ids(repo.search("Testville", null, null)));
    }

    @Test
    void charIdRoundTripsAsFourCharacters() {
        seed();
        assertEquals("VOBL", repo.findById("VOBL").orElseThrow().getId());
    }

    @Test
    void version_startsAtZero_andRisesOnlyWhenAColumnChanges() {
        seed();
        Airport a = repo.findById("VOBL").orElseThrow();
        assertEquals(0L, a.getVersion());
        a.updateDetails(a.getName(), a.getCity(), a.getState(), a.getCountry());   // nothing changes
        repo.flush();
        assertEquals(0L, a.getVersion());
        a.updateDetails("Another Name", a.getCity(), a.getState(), a.getCountry());
        repo.flush();
        assertEquals(1L, a.getVersion());
    }
}
