package com.nr.ams.dto;

/** An airport plus its current ETag. Never sent as JSON whole: the airport is the body, the etag a header. */
public record AirportResult(AirportResponse airport, String etag) {
}
