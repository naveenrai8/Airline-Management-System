package com.nr.ams.service;

import com.nr.ams.config.AirportProperties;
import com.nr.ams.dto.AirportCreateRequest;
import com.nr.ams.dto.AirportResponse;
import com.nr.ams.dto.AirportUpdateRequest;
import com.nr.ams.entity.Airport;
import com.nr.ams.repository.AirportInfoRepository;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Airport search and admin operations. Owns the transactions and returns DTOs (OSIV is off). */
@Service
public class AirportInfoService {

    private static final Pattern ICAO = Pattern.compile("^[A-Z]{4}$");

    private final AirportInfoRepository repository;
    private final AirportProperties properties;

    public AirportInfoService(AirportInfoRepository repository, AirportProperties properties) {
        this.repository = repository;
        this.properties = properties;
    }

    /** Searches operational airports by city, with optional state and country (BR-1 to BR-6). */
    @Transactional(readOnly = true)
    public List<AirportResponse> search(String city, String state, String country) {
        String cityKey = TextNormalizer.searchKey(city);
        if (cityKey == null) {
            return List.of();
        }
        return repository.search(cityKey, TextNormalizer.searchKey(state), TextNormalizer.searchKey(country))
                .stream().map(AirportResponse::from).toList();
    }

    /** Adds all airports or none (BR-8, BR-9). */
    @Transactional
    public List<AirportResponse> addAll(List<AirportCreateRequest> requests) {
        int limit = properties.bulkMaxSize();
        if (requests.size() > limit) {
            throw new BatchTooLargeException(requests.size(), limit);
        }
        Set<String> seen = new HashSet<>();
        Set<String> conflicts = new TreeSet<>();
        for (AirportCreateRequest r : requests) {
            if (!seen.add(r.icao())) {
                conflicts.add(r.icao());
            }
        }
        repository.findAllById(seen).forEach(a -> conflicts.add(a.getId()));
        if (!conflicts.isEmpty()) {
            throw new DuplicateAirportException(conflicts);
        }
        List<Airport> entities = new ArrayList<>();
        for (AirportCreateRequest r : requests) {
            entities.add(new Airport(r.icao(), r.airportName(), r.city(), r.state(), r.country()));
        }
        try {
            return repository.saveAllAndFlush(entities).stream().map(AirportResponse::from).toList();
        } catch (DataIntegrityViolationException e) {
            // Another request inserted the same ICAO between our check and the insert.
            throw new DuplicateAirportException(new TreeSet<>(seen));
        }
    }

    /** Replaces name, city, state and country; leaves the operational flag alone (BR-10). */
    @Transactional
    public AirportResponse update(String icao, AirportUpdateRequest request) {
        Airport airport = load(icao);
        airport.updateDetails(request.airportName(), request.city(), request.state(), request.country());
        return AirportResponse.from(airport);
    }

    /** Switches an airport on or off (BR-11, idempotent). */
    @Transactional
    public void setOperational(String icao, boolean operational) {
        load(icao).setOperational(operational);
    }

    private Airport load(String rawIcao) {
        String icao = TextNormalizer.icao(rawIcao);
        if (icao == null || !ICAO.matcher(icao).matches()) {
            throw new InvalidIcaoException(rawIcao);
        }
        return repository.findById(icao).orElseThrow(() -> new AirportNotFoundException(icao));
    }
}
