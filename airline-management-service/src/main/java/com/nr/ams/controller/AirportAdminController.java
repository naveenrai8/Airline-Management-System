package com.nr.ams.controller;

import com.nr.ams.dto.AirportCreateRequest;
import com.nr.ams.dto.AirportResponse;
import com.nr.ams.dto.AirportResult;
import com.nr.ams.dto.AirportUpdateRequest;
import com.nr.ams.service.AirportInfoService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Admin endpoints for airports. */
@RestController
@RequestMapping("/admin/airports")
public class AirportAdminController {

    private final AirportInfoService service;

    public AirportAdminController(AirportInfoService service) {
        this.service = service;
    }

    /** POST /admin/airports: add many airports, all or none. */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public List<AirportResponse> addAll(
            @RequestBody @NotEmpty List<@NotNull @Valid AirportCreateRequest> requests) {
        return service.addAll(requests);
    }

    /** GET /admin/airports/{icao}: one airport (on or off) with its ETag. */
    @GetMapping("/{icao}")
    public ResponseEntity<AirportResponse> get(@PathVariable String icao) {
        AirportResult result = service.get(icao);
        return ResponseEntity.ok().eTag(result.etag()).body(result.airport());
    }

    /** PUT /admin/airports/{icao}: replace name, city, state, country. */
    @PutMapping("/{icao}")
    public ResponseEntity<AirportResponse> update(
            @PathVariable String icao,
            @RequestHeader(name = HttpHeaders.IF_MATCH, required = false) String ifMatch,
            @RequestBody @Valid AirportUpdateRequest request) {
        AirportResult result = service.update(icao, ifMatch, request);
        return ResponseEntity.ok().eTag(result.etag()).body(result.airport());
    }

    /** PUT /admin/airports/{icao}/operational: switch the airport back on. */
    @PutMapping("/{icao}/operational")
    public ResponseEntity<Void> switchOn(
            @PathVariable String icao,
            @RequestHeader(name = HttpHeaders.IF_MATCH, required = false) String ifMatch) {
        String etag = service.setOperational(icao, true, ifMatch);
        return ResponseEntity.noContent().eTag(etag).build();
    }

    /** DELETE /admin/airports/{icao}: switch the airport off (soft delete). */
    @DeleteMapping("/{icao}")
    public ResponseEntity<Void> switchOff(
            @PathVariable String icao,
            @RequestHeader(name = HttpHeaders.IF_MATCH, required = false) String ifMatch) {
        String etag = service.setOperational(icao, false, ifMatch);
        return ResponseEntity.ok().eTag(etag).build();
    }
}
