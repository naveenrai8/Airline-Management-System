package com.nr.ams.dto;

import com.nr.ams.service.TextNormalizer;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body of PUT /admin/airports/{icao}. Fields are normalised on construction, before validation runs. */
public record AirportUpdateRequest(
        @NotBlank @Size(max = 128) String airportName,
        @NotBlank @Size(max = 64) String city,
        @Size(max = 64) String state,
        @NotBlank @Size(max = 64) String country) {

    /** Normalises every field before Bean Validation runs (BR-12). */
    public AirportUpdateRequest {
        airportName = TextNormalizer.name(airportName);
        city = TextNormalizer.name(city);
        state = TextNormalizer.nameOrNull(state);
        country = TextNormalizer.name(country);
    }
}
