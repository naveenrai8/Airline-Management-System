package com.nr.ams.service;

/** Thrown when a path ICAO is not 4 letters. */
public class InvalidIcaoException extends RuntimeException {
    public InvalidIcaoException(String icao) {
        super("ICAO must be 4 letters: " + icao);
    }
}
