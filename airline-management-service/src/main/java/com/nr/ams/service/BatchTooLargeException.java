package com.nr.ams.service;

/** Thrown when a batch has more airports than ams.airport.bulk-max-size. */
public class BatchTooLargeException extends RuntimeException {
    public BatchTooLargeException(int size, int limit) {
        super("Batch has " + size + " airports; the limit is " + limit);
    }
}
