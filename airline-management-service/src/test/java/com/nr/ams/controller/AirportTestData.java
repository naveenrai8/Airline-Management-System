package com.nr.ams.controller;

import com.nr.ams.entity.Airport;
import com.nr.ams.repository.AirportInfoRepository;
import java.util.List;

/** The four test airports from the spec (section 5) and cleanup helpers. Tests only delete their own rows. */
final class AirportTestData {

    static final List<String> SEEDED_IDS = List.of("VOBL", "EGLL", "EGLC", "CYXU");
    static final List<String> ADDED_IDS = List.of("VABB", "VOMM", "VIDP", "KLAS");

    private AirportTestData() {
    }

    static void seed(AirportInfoRepository repo) {
        repo.saveAll(List.of(
                new Airport("VOBL", "Kempegowda International Airport", "Bengaluru", "Karnataka", "India"),
                new Airport("EGLL", "Heathrow Airport", "London", "England", "United Kingdom"),
                new Airport("EGLC", "London City Airport", "London", "England", "United Kingdom"),
                new Airport("CYXU", "London International Airport", "London", "Ontario", "Canada")));
    }

    static void cleanUp(AirportInfoRepository repo) {
        repo.deleteAllById(SEEDED_IDS);
        repo.deleteAllById(ADDED_IDS);
    }
}
