package com.nr.ams.dto;

import com.nr.ams.entity.Airport;

/** Airport as returned by the API. */
public record AirportResponse(String icao, String airportName, String city, String state, String country) {

    /** Maps an entity to its response shape. */
    public static AirportResponse from(Airport a) {
        return new AirportResponse(a.getId(), a.getName(), a.getCity(), a.getState(), a.getCountry());
    }
}
