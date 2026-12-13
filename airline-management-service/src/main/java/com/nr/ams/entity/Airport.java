package com.nr.ams.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.springframework.data.domain.Persistable;

/**
 * Row of the {@code airport} table. The id is the ICAO code, set by the caller.
 * Implements {@link Persistable} so {@code save()} always inserts and never merges over an existing ICAO.
 */
@Entity
@Table(name = "airport")
@DynamicUpdate
@Getter
@NoArgsConstructor
public class Airport implements Persistable<String> {

    @Id
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "id", columnDefinition = "char(4)", nullable = false)
    private String id;

    @Column(name = "name", nullable = false, length = 128)
    private String name;

    @Column(name = "city", nullable = false, length = 64)
    private String city;

    @Column(name = "state", length = 64)
    private String state;

    @Column(name = "country", nullable = false, length = 64)
    private String country;

    @Column(name = "is_operational", nullable = false)
    private boolean operational;

    /** Optimistic-locking counter. Internal: never in a response, never read from a request. */
    @Version
    @Column(name = "version", nullable = false)
    private long version;

    /** True until the entity is persisted or loaded; makes save() call persist(). */
    @Transient
    private boolean newEntity = true;

    /** Builds a new, operational airport that has not been saved yet. */
    public Airport(String id, String name, String city, String state, String country) {
        this.id = id;
        this.name = name;
        this.city = city;
        this.state = state;
        this.country = country;
        this.operational = true;
    }

    /** Replaces the four editable fields. Never touches the operational flag. */
    public void updateDetails(String name, String city, String state, String country) {
        this.name = name;
        this.city = city;
        this.state = state;
        this.country = country;
    }

    /** Switches the airport on (true) or off (false). */
    public void setOperational(boolean operational) {
        this.operational = operational;
    }

    @Override
    public boolean isNew() {
        return newEntity;
    }

    /** Marks the entity as no longer new once it is loaded or inserted. */
    @PostLoad
    @PostPersist
    void markNotNew() {
        this.newEntity = false;
    }
}
