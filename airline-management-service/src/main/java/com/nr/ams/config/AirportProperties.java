package com.nr.ams.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Airport settings from {@code ams.airport.*}.
 *
 * @param bulkMaxSize most airports one POST /admin/airports may carry
 */
@ConfigurationProperties("ams.airport")
public record AirportProperties(int bulkMaxSize) {
}
