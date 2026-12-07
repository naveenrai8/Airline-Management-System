package com.nr.ams.dto;

import com.nr.ams.service.TextNormalizer;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** One item of POST /admin/airports. Fields are normalised on construction, before validation runs. */
public record AirportCreateRequest(
        @NotBlank @Pattern(regexp = "^[A-Z]{4}$") String icao,
        @NotBlank @Size(max = 128) String airportName,
        @NotBlank @Size(max = 64) String city,
        @Size(max = 64) String state,
        @NotBlank @Size(max = 64) String country) {

    /** Normalises every field before Bean Validation runs (BR-7, BR-12). */
    public AirportCreateRequest {
        icao = TextNormalizer.icao(icao);
        airportName = TextNormalizer.name(airportName);
        city = TextNormalizer.name(city);
        state = TextNormalizer.nameOrNull(state);
        country = TextNormalizer.name(country);
    }
}
