package com.nr.ams.controller;

import com.nr.ams.entity.Airport;
import com.nr.ams.repository.AirportInfoRepository;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * The five test airports from the spec (section 5) and cleanup helpers.
 * Tests only delete their own ICAOs, never the whole table.
 */
public final class AirportTestData {

    public static final List<String> SEEDED_IDS = List.of("VOBL", "EGLL", "EGLC", "CYXU", "LTFM");
    /** ICAOs that tests add through POST, plus ICAOs that must never be saved (AC-23). */
    public static final List<String> ADDED_IDS = List.of("VABB", "VOMM", "VIDP", "KLAS", "ASSB", "ISTN");
    /** Every ICAO any test uses; cleanup deletes exactly these. */
    public static final List<String> ALL_IDS = List.of(
            "VOBL", "EGLL", "EGLC", "CYXU", "LTFM", "VABB", "VOMM", "VIDP", "KLAS", "ASSB", "ISTN");

    private AirportTestData() {
    }

    /** Inserts the five test airports, all operational, version 0. */
    public static void seed(AirportInfoRepository repo) {
        repo.saveAll(List.of(
                new Airport("VOBL", "Kempegowda International Airport", "Bengaluru", "Karnataka", "India"),
                new Airport("EGLL", "Heathrow Airport", "London", "England", "United Kingdom"),
                new Airport("EGLC", "London City Airport", "London", "England", "United Kingdom"),
                new Airport("CYXU", "London International Airport", "London", "Ontario", "Canada"),
                new Airport("LTFM", "İstanbul Airport", "İstanbul", null, "Türkiye")));
    }

    /** Deletes the rows of every ICAO the tests use. */
    public static void cleanUp(JdbcTemplate jdbc) {
        deleteIds(jdbc, ALL_IDS);
    }

    /** Deletes the rows with these ICAOs only. */
    public static void deleteIds(JdbcTemplate jdbc, Collection<String> ids) {
        if (ids.isEmpty()) {
            return;
        }
        String marks = String.join(",", ids.stream().map(i -> "?").toList());
        jdbc.update("DELETE FROM airport WHERE id IN (" + marks + ")", ids.toArray());
    }

    /** The whole row, or null when there is no such row. */
    public static Map<String, Object> row(JdbcTemplate jdbc, String id) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT id, name, city, state, country, is_operational, version FROM airport WHERE id = ?", id);
        return rows.isEmpty() ? null : rows.get(0);
    }

    /** How many of these ICAOs are in the table (looks only at the given ICAOs). */
    public static int countOf(JdbcTemplate jdbc, Collection<String> ids) {
        String marks = String.join(",", ids.stream().map(i -> "?").toList());
        Integer n = jdbc.queryForObject("SELECT count(*) FROM airport WHERE id IN (" + marks + ")",
                Integer.class, ids.toArray());
        return n == null ? 0 : n;
    }
}
