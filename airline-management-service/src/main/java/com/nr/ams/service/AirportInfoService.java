package com.nr.ams.service;

import com.nr.ams.config.AirportProperties;
import com.nr.ams.dto.AirportCreateRequest;
import com.nr.ams.dto.AirportResponse;
import com.nr.ams.dto.AirportResult;
import com.nr.ams.dto.AirportUpdateRequest;
import com.nr.ams.entity.Airport;
import com.nr.ams.repository.AirportInfoRepository;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Airport search and admin operations. Owns the transactions and returns DTOs (OSIV is off). */
@Service
public class AirportInfoService {

    private static final Pattern ICAO = Pattern.compile("^[A-Z]{4}$");
    private static final String UNIQUE_VIOLATION = "23505";

    private final AirportInfoRepository repository;
    private final AirportProperties properties;
    private final AirportEtags etags;

    public AirportInfoService(AirportInfoRepository repository, AirportProperties properties, AirportEtags etags) {
        this.repository = repository;
        this.properties = properties;
        this.etags = etags;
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

    /** Loads one airport, on or off, with its current ETag. */
    @Transactional(readOnly = true)
    public AirportResult get(String rawIcao) {
        String icao = checkIcao(rawIcao);
        Airport airport = repository.findById(icao).orElseThrow(() -> new AirportNotFoundException(icao));
        return result(airport);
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
            if (!isUniqueViolation(e)) {
                throw e;
            }
            // Another request inserted the same ICAO between our check and the insert.
            throw new DuplicateAirportException(new TreeSet<>(seen));
        }
    }

    /** Replaces name, city, state and country; leaves the operational flag alone (BR-10, BR-13). */
    @Transactional
    public AirportResult update(String icao, String ifMatch, AirportUpdateRequest request) {
        Airport airport = loadForChange(icao, ifMatch);
        airport.updateDetails(request.airportName(), request.city(), request.state(), request.country());
        flush(airport.getId());
        return result(airport);
    }

    /** Switches an airport on or off (BR-11, BR-13). Returns the new ETag. */
    @Transactional
    public String setOperational(String icao, boolean operational, String ifMatch) {
        Airport airport = loadForChange(icao, ifMatch);
        airport.setOperational(operational);
        flush(airport.getId());
        return etags.of(airport.getId(), airport.getVersion());
    }

    private AirportResult result(Airport airport) {
        return new AirportResult(AirportResponse.from(airport), etags.of(airport.getId(), airport.getVersion()));
    }

    /** BR-13 steps 1 to 4. */
    private Airport loadForChange(String rawIcao, String ifMatch) {
        String icao = checkIcao(rawIcao);
        if (ifMatch == null || TextNormalizer.trim(ifMatch).isEmpty()) {
            throw new IfMatchRequiredException();
        }
        Airport airport = repository.findById(icao).orElseThrow(() -> new AirportNotFoundException(icao));
        if (!etags.matches(ifMatch, icao, airport.getVersion())) {
            throw new AirportChangedException(icao);
        }
        return airport;
    }

    private void flush(String icao) {
        try {
            repository.flush();
        } catch (OptimisticLockingFailureException e) {
            throw new AirportChangedException(icao);
        }
    }

    /** BR-7: trim, check 4 ASCII letters, then upper-case. */
    private static String checkIcao(String rawIcao) {
        String icao = TextNormalizer.icao(rawIcao);
        if (icao == null || !ICAO.matcher(icao).matches()) {
            throw new InvalidIcaoException(TextNormalizer.trim(rawIcao));
        }
        return icao;
    }

    private static boolean isUniqueViolation(Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof ConstraintViolationException cve && UNIQUE_VIOLATION.equals(cve.getSQLState())) {
                return true;
            }
            if (t instanceof SQLException sql && UNIQUE_VIOLATION.equals(sql.getSQLState())) {
                return true;
            }
        }
        return false;
    }
}
