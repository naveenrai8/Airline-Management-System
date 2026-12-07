package com.nr.ams.controller;

import com.nr.ams.service.AirportNotFoundException;
import com.nr.ams.service.BatchTooLargeException;
import com.nr.ams.service.DuplicateAirportException;
import com.nr.ams.service.InvalidIcaoException;
import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Turns service exceptions into RFC 7807 ProblemDetail responses. */
@RestControllerAdvice
public class ApiExceptionHandler {

    /** 404 when the ICAO is unknown. */
    @ExceptionHandler(AirportNotFoundException.class)
    public ProblemDetail notFound(AirportNotFoundException e, HttpServletRequest request) {
        return problem(HttpStatus.NOT_FOUND, e, request);
    }

    /** 409 when an ICAO already exists or repeats. */
    @ExceptionHandler(DuplicateAirportException.class)
    public ProblemDetail conflict(DuplicateAirportException e, HttpServletRequest request) {
        return problem(HttpStatus.CONFLICT, e, request);
    }

    /** 400 for an oversized batch or a malformed ICAO. */
    @ExceptionHandler({BatchTooLargeException.class, InvalidIcaoException.class})
    public ProblemDetail badRequest(RuntimeException e, HttpServletRequest request) {
        return problem(HttpStatus.BAD_REQUEST, e, request);
    }

    private static ProblemDetail problem(HttpStatus status, RuntimeException e, HttpServletRequest request) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(status, e.getMessage());
        pd.setInstance(URI.create(request.getRequestURI()));
        return pd;
    }
}
