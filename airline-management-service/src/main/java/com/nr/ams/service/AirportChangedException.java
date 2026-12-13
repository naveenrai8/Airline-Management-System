package com.nr.ams.service;

/** Thrown when If-Match is stale or wrong, or the row changed between the service's read and write. */
public class AirportChangedException extends RuntimeException {
    public AirportChangedException(String icao) {
        super("Airport " + icao + " was changed by another request. Reload it and try again.");
    }
}
