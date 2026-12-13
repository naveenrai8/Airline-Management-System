package com.nr.ams.controller;

import com.nr.ams.service.AirportChangedException;
import com.nr.ams.service.AirportNotFoundException;
import com.nr.ams.service.BatchTooLargeException;
import com.nr.ams.service.DuplicateAirportException;
import com.nr.ams.service.IfMatchRequiredException;
import com.nr.ams.service.InvalidIcaoException;
import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/** Turns service exceptions into RFC 7807 ProblemDetail responses. */
@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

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

    /** 428 when If-Match is missing or blank. */
    @ExceptionHandler(IfMatchRequiredException.class)
    public ProblemDetail preconditionRequired(IfMatchRequiredException e, HttpServletRequest request) {
        return problem(HttpStatus.PRECONDITION_REQUIRED, e, request);
    }

    /** 412 when If-Match is stale or wrong, or the row changed between read and write. */
    @ExceptionHandler(AirportChangedException.class)
    public ProblemDetail preconditionFailed(AirportChangedException e, HttpServletRequest request) {
        return problem(HttpStatus.PRECONDITION_FAILED, e, request);
    }

    /** 400 for an oversized batch or a malformed ICAO. */
    @ExceptionHandler({BatchTooLargeException.class, InvalidIcaoException.class})
    public ProblemDetail badRequest(RuntimeException e, HttpServletRequest request) {
        return problem(HttpStatus.BAD_REQUEST, e, request);
    }

    /** Spring's own 400s (validation, unreadable body) get the request path as {@code instance} too. */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body, HttpHeaders headers,
                                                             HttpStatusCode statusCode, WebRequest request) {
        ResponseEntity<Object> response = super.handleExceptionInternal(ex, body, headers, statusCode, request);
        if (response != null && response.getBody() instanceof ProblemDetail pd && pd.getInstance() == null
                && request instanceof ServletWebRequest servletRequest) {
            pd.setInstance(URI.create(servletRequest.getRequest().getRequestURI()));
        }
        return response;
    }

    private static ProblemDetail problem(HttpStatus status, RuntimeException e, HttpServletRequest request) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(status, e.getMessage());
        pd.setInstance(URI.create(request.getRequestURI()));
        return pd;
    }
}
