package com.nr.ams.service;

/** Thrown when an ICAO is not in the airport table. */
public class AirportNotFoundException extends RuntimeException {
    public AirportNotFoundException(String icao) {
        super("Airport " + icao + " not found");
    }
}
