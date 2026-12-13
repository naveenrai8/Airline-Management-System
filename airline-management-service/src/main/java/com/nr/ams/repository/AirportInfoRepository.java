package com.nr.ams.repository;

import com.nr.ams.entity.Airport;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Data access for airports. */
public interface AirportInfoRepository extends JpaRepository<Airport, String> {

    /**
     * Finds operational airports by city, and optionally state and country (BR-1 to BR-5).
     * Arguments are trimmed and collapsed but not lower-cased: Postgres lower-cases both sides (BR-1).
     * State and country may be null for "any".
     */
    @Query("""
            SELECT a FROM Airport a
            WHERE a.operational = true
              AND lower(a.city) = lower(CAST(:city AS string))
              AND (:state IS NULL OR lower(a.state) = lower(CAST(:state AS string)))
              AND (:country IS NULL OR lower(a.country) = lower(CAST(:country AS string)))
            ORDER BY lower(a.country), lower(a.state) NULLS LAST, lower(a.city), lower(a.name), a.id
            """)
    List<Airport> search(@Param("city") String city,
                         @Param("state") String state,
                         @Param("country") String country);
}
