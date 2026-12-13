package com.nr.ams.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

/** No database: only the properties class and Bean Validation. */
class AirportPropertiesTest {

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(AirportProperties.class)
    static class Config {
    }

    private final ApplicationContextRunner runner = new ApplicationContextRunner().withUserConfiguration(Config.class);

    /** The whole chain of messages of the start-up failure, with dashes removed and lower-cased. */
    private static String failureText(Throwable failure) {
        StringBuilder sb = new StringBuilder();
        for (Throwable t = failure; t != null; t = t.getCause()) {
            sb.append(t).append(' ');
        }
        return sb.toString().replace("-", "").toLowerCase();
    }

    @Test
    void validValues_bind() {
        runner.withPropertyValues("ams.airport.bulk-max-size=5", "ams.airport.etag-secret=s3cret")
                .run(context -> {
                    assertNull(context.getStartupFailure());
                    AirportProperties p = context.getBean(AirportProperties.class);
                    assertEquals(5, p.bulkMaxSize());
                    assertEquals("s3cret", p.etagSecret());
                });
    }

    @Test
    void bulkMaxSize_zeroOrNegative_failsStartup() {
        for (String value : new String[] {"0", "-1"}) {
            runner.withPropertyValues("ams.airport.bulk-max-size=" + value, "ams.airport.etag-secret=s3cret")
                    .run(context -> {
                        assertNotNull(context.getStartupFailure(), "bulk-max-size=" + value + " must fail");
                        assertTrue(failureText(context.getStartupFailure()).contains("bulkmaxsize"),
                                "the failure must name the key: " + context.getStartupFailure());
                    });
        }
    }

    @Test
    void etagSecret_blank_failsStartup() {
        for (String value : new String[] {"", "   "}) {
            runner.withPropertyValues("ams.airport.bulk-max-size=100", "ams.airport.etag-secret=" + value)
                    .run(context -> {
                        assertNotNull(context.getStartupFailure(), "blank etag-secret must fail");
                        assertTrue(failureText(context.getStartupFailure()).contains("etagsecret"),
                                "the failure must name the key: " + context.getStartupFailure());
                    });
        }
        // Not set at all is also refused.
        runner.withPropertyValues("ams.airport.bulk-max-size=100").run(context -> {
            assertNotNull(context.getStartupFailure(), "missing etag-secret must fail");
            assertTrue(failureText(context.getStartupFailure()).contains("etagsecret"));
        });
    }
}
