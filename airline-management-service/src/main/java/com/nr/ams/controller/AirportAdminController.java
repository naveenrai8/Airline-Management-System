package com.nr.ams.controller;

import com.nr.ams.dto.AirportCreateRequest;
import com.nr.ams.dto.AirportResponse;
import com.nr.ams.dto.AirportUpdateRequest;
import com.nr.ams.service.AirportInfoService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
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
    public List<AirportResponse> addAll(@RequestBody @NotEmpty List<@Valid AirportCreateRequest> requests) {
        return service.addAll(requests);
    }

    /** PUT /admin/airports/{icao}: replace name, city, state, country. */
    @PutMapping("/{icao}")
    public AirportResponse update(@PathVariable String icao, @RequestBody @Valid AirportUpdateRequest request) {
        return service.update(icao, request);
    }

    /** PUT /admin/airports/{icao}/operational: switch the airport back on. */
    @PutMapping("/{icao}/operational")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void switchOn(@PathVariable String icao) {
        service.setOperational(icao, true);
    }

    /** DELETE /admin/airports/{icao}: switch the airport off (soft delete). */
    @DeleteMapping("/{icao}")
    public void switchOff(@PathVariable String icao) {
        service.setOperational(icao, false);
    }
}
