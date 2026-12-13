package com.nr.ams.config;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Airport settings from {@code ams.airport.*}.
 *
 * @param bulkMaxSize most airports one POST /admin/airports may carry
 * @param etagSecret  HMAC key for the admin ETags (BR-13)
 */
@Validated
@ConfigurationProperties("ams.airport")
public record AirportProperties(@Positive int bulkMaxSize, @NotBlank String etagSecret) {
}
