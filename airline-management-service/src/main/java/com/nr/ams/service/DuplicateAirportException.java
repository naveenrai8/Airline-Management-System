package com.nr.ams.service;

import java.util.Collection;

/** Thrown when a batch holds ICAOs that already exist or repeat. */
public class DuplicateAirportException extends RuntimeException {
    public DuplicateAirportException(Collection<String> icaos) {
        super("Airports already exist: " + String.join(", ", icaos));
    }
}
