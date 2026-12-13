package com.nr.ams.service;

/** Thrown when an admin change has no (or a blank) If-Match header. */
public class IfMatchRequiredException extends RuntimeException {
    public IfMatchRequiredException() {
        super("If-Match header is required");
    }
}
