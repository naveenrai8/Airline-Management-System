package com.nr.ams.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.nr.ams.TestcontainersConfiguration;
import com.nr.ams.controller.AirportTestData;
import com.nr.ams.dto.AirportUpdateRequest;
import com.nr.ams.repository.AirportInfoRepository;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * AC-26: the row changes between the service's read and its write, with the same, correct ETag.
 * Not {@code @Transactional}: the other transaction must really commit.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class AirportInfoServiceConcurrencyIntegrationTest {

    private static final String MESSAGE = "Airport EGLC was changed by another request. Reload it and try again.";

    @Autowired AirportInfoService service;
    @Autowired AirportInfoRepository repo;
    @Autowired AirportEtags etags;
    @Autowired JdbcTemplate jdbc;
    @Autowired PlatformTransactionManager txManager;

    @BeforeEach
    void seed() {
        AirportTestData.cleanUp(jdbc);
        AirportTestData.seed(repo);
    }

    @AfterEach
    void cleanUp() {
        AirportTestData.cleanUp(jdbc);
    }

    /**
     * Outer transaction: read EGLC (version 0). A second transaction (own connection) commits a change and bumps
     * the version. Back in the outer transaction, run the service call, which joins it and sees the cached entity.
     * Returns the exception the call threw. The outer transaction is rolled back, so only the second one commits.
     */
    private Throwable callWhileRowChangesMeanwhile(Runnable serviceCall) {
        AtomicReference<Throwable> thrown = new AtomicReference<>();
        new TransactionTemplate(txManager).executeWithoutResult(outer -> {
            assertNotNull(repo.findById("EGLC").orElseThrow());           // call 1: version 0 is now cached
            TransactionTemplate other = new TransactionTemplate(txManager);
            other.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
            other.executeWithoutResult(inner -> jdbc.update(
                    "UPDATE airport SET name = 'Changed Elsewhere', version = version + 1 WHERE id = 'EGLC'"));
            try {
                serviceCall.run();                                          // call 2
            } catch (Throwable t) {
                thrown.set(t);
            }
            outer.setRollbackOnly();
        });
        return thrown.get();
    }

    private void assertOtherTransactionsValuesKept(boolean expectedOperational) {
        Map<String, Object> row = AirportTestData.row(jdbc, "EGLC");
        assertEquals("Changed Elsewhere", row.get("name"));
        assertEquals(1L, ((Number) row.get("version")).longValue());
        assertEquals(expectedOperational, row.get("is_operational"));
        assertEquals("London", row.get("city"));
        assertEquals("England", row.get("state"));
        assertEquals("United Kingdom", row.get("country"));
    }

    @Test
    void update_rowChangedMeanwhile_throwsAirportChanged() {
        String etag = etags.of("EGLC", 0);
        Throwable t = callWhileRowChangesMeanwhile(() -> service.update("EGLC", etag,
                new AirportUpdateRequest("My Late Name", "Paris", "Ile-de-France", "France")));
        assertThrows(AirportChangedException.class, () -> {
            throw t;
        });
        assertEquals(MESSAGE, t.getMessage());
        assertOtherTransactionsValuesKept(true);
    }

    @Test
    void switchOff_rowChangedMeanwhile_throwsAirportChanged() {
        String etag = etags.of("EGLC", 0);
        Throwable t = callWhileRowChangesMeanwhile(() -> service.setOperational("EGLC", false, etag));
        assertThrows(AirportChangedException.class, () -> {
            throw t;
        });
        assertEquals(MESSAGE, t.getMessage());
        assertOtherTransactionsValuesKept(true);
    }

    @Test
    void switchOn_rowChangedMeanwhile_throwsAirportChanged() {
        jdbc.update("UPDATE airport SET is_operational = false WHERE id = 'EGLC'");   // EGLC is off at the start
        String etag = etags.of("EGLC", 0);
        Throwable t = callWhileRowChangesMeanwhile(() -> service.setOperational("EGLC", true, etag));
        assertThrows(AirportChangedException.class, () -> {
            throw t;
        });
        assertEquals(MESSAGE, t.getMessage());
        assertOtherTransactionsValuesKept(false);
    }
}
