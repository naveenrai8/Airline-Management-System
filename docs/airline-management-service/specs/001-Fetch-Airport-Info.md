# SPEC-001: Fetch-Airport-Info

| Field | Value |
|---|---|
| Status | Done |
| Project | `airline-management-service` |
| Scenario | `scenarios.md` → `## Fetch-Airport-Info` |
| Depends on | None (but see "Before you start" in section 7) |
| Last updated | 2026-12-06 |

## 1. Goal

A user can find the airports in a city by typing the city name, which is easier to remember than an ICAO code.
The user can also give the state and the country to narrow the result.
Admins can add airports in bulk, fix an airport's details, and switch an airport off and on again without deleting it.

## 2. Scope

**In scope**

- Public, in `AirportController`: `GET /airports` to search by city, with optional state and country.
- Admin, in `AirportAdminController`, under `/admin/airports`:
  - `POST /admin/airports` to add many airports in one call, with name and place normalised.
  - `PUT /admin/airports/{icao}` to update an airport's name, city, state and country.
  - `PUT /admin/airports/{icao}/operational` to switch an airport back on.
  - `DELETE /admin/airports/{icao}` to switch an airport off (soft delete).
- A configurable batch limit for `POST`, default 100, in `application.yaml`.
- `V1__init_tables.sql` changed in place: no `short_name`, a new `is_operational` column, and the search index. The local database is reset once so V1 runs again (section 5).

**Out of scope**

- Spelling correction of city, state or country (for example, `Bangalore` does not find `Bengaluru`).
- Search by prefix of city, state or country (for example, `Ben` does not find `Bengaluru`).
- Authentication and authorisation. The admin endpoints are open for now. They sit under `/admin/...` so a later spec can protect them with one rule.
- Terminals, gates and routes of an airport.
- Hard delete of an airport.

## 3. Acceptance criteria

All ACs start from the test airports listed in section 5 ("Test data"), unless the AC says otherwise.

To keep the ACs short, an airport in a response is written as its ICAO code (for example `[CYXU, EGLL]`), in the order it must appear.
The full shape of an airport is in section 4.

### Search (public)

**AC-1: More than one airport in the city (test case 1)**
- Given the test airports
- When `GET /airports?city=London`
- Then status is `200` and the body is `[CYXU, EGLL, EGLC]`, in this order.
- Why this order: Canada comes before United Kingdom; inside England, `Heathrow Airport` comes before `London City Airport` (BR-5).

The full body for AC-1:

```json
[
  { "icao": "CYXU", "airportName": "London International Airport", "city": "London", "state": "Ontario", "country": "Canada" },
  { "icao": "EGLL", "airportName": "Heathrow Airport", "city": "London", "state": "England", "country": "United Kingdom" },
  { "icao": "EGLC", "airportName": "London City Airport", "city": "London", "state": "England", "country": "United Kingdom" }
]
```

**AC-2: Only one airport in the city (test case 2)**
- Given the test airports
- When `GET /airports?city=Bengaluru`
- Then status is `200` and the body is:

```json
[
  { "icao": "VOBL", "airportName": "Kempegowda International Airport", "city": "Bengaluru", "state": "Karnataka", "country": "India" }
]
```

**AC-3: City and state narrow the result (test case 3)**
- Given the test airports
- When `GET /airports?city=London&state=England`
- Then status is `200` and the body is `[EGLL, EGLC]`.
- And `GET /airports?city=Bengaluru&state=Karnataka` returns `[VOBL]`.

**AC-4: City, state and country narrow the result (test case 4)**
- Given the test airports
- When `GET /airports?city=London&state=Ontario&country=Canada`
- Then status is `200` and the body is `[CYXU]`.
- And `GET /airports?city=Bengaluru&state=Karnataka&country=India` returns `[VOBL]`.

**AC-5: Search ignores upper and lower case, and extra spaces**
- Given the test airports
- When `GET /airports?city=bengaluru&state=karnataka&country=india`
- Then status is `200` and the body is `[VOBL]`.
- And the body shows `Bengaluru`, `Karnataka`, `India` as stored, not in lower case (BR-6).
- And `GET /airports?city=LONDON&state=ontario` returns `[CYXU]`.
- And `GET /airports?city=London&country=United%20%20%20Kingdom` (three spaces) returns `[EGLL, EGLC]` (BR-2).

**AC-6: No match returns an empty list (test case 5)**
- Given the test airports
- When any of these requests is made:

| Request | Why there is no match |
|---|---|
| `GET /airports?city=Bangalore` | Another name for Bengaluru, but not the name stored |
| `GET /airports?city=Ben` | Prefix only; no prefix search |
| `GET /airports?city=Paris` | No airport stored for this city |
| `GET /airports?city=London&state=Karnataka` | State does not match |
| `GET /airports?city=London&country=India` | Country does not match |
| `GET /airports?city=Bengaluru&state=Karnataka&country=Canada` | Country does not match |
| `GET /airports` | City is missing |
| `GET /airports?city=` | City is empty |
| `GET /airports?city=%20%20` | City is only spaces |

- Then status is `200` and the body is `[]` for each one.

### Soft delete and switch back on (admin)

**AC-7: Delete switches the airport off (test case 6)**
- Given the test airports
- When `DELETE /admin/airports/EGLC`
- Then status is `200` with no body.
- And the `airport` row for `EGLC` still exists, with `is_operational = false`.

**AC-8: A switched-off airport is not returned by search (test case 7)**
- Given the test airports, and `EGLC` was deleted as in AC-7
- When `GET /airports?city=London`
- Then status is `200` and the body is `[CYXU, EGLL]`.

**AC-9: Switching an airport back on makes it searchable again**
- Given `EGLC` was deleted as in AC-7
- When `PUT /admin/airports/EGLC/operational`
- Then status is `204` with no body.
- And `GET /airports?city=London` returns `[CYXU, EGLL, EGLC]`.

**AC-10: Delete and switch-on can be repeated safely**
- Given `EGLC` was deleted as in AC-7
- When `DELETE /admin/airports/EGLC` is called again
- Then status is `200` with no body, and the row still has `is_operational = false`.
- And `PUT /admin/airports/EGLL/operational` on an airport that is already on returns `204` and changes nothing.

### Bulk add (admin)

**AC-11: Add many airports in one call**
- Given the test airports
- When `POST /admin/airports` with this body:

```json
[
  { "icao": "VABB", "airportName": "Chhatrapati Shivaji Maharaj International Airport", "city": "Mumbai", "state": "Maharashtra", "country": "India" },
  { "icao": "VOMM", "airportName": "Chennai International Airport", "city": "Chennai", "state": "Tamil Nadu", "country": "India" }
]
```

- Then status is `201` and the body is the two saved airports, in the same order as the request.
- And both rows exist with `is_operational = true`.
- And `GET /airports?city=Mumbai` returns `[VABB]`.

**AC-12: Text is normalised before it is saved**
- Given the test airports
- When `POST /admin/airports` with this body:

```json
[
  { "icao": " vidp ", "airportName": "  indira   gandhi international airport ", "city": "new    delhi", "state": "delhi", "country": "india" },
  { "icao": "klas", "airportName": "harry reid INTERNATIONAL airport (LAS)", "city": "las vegas", "state": "nevada", "country": "USA" }
]
```

- Then status is `201` and the body is:

```json
[
  { "icao": "VIDP", "airportName": "Indira Gandhi International Airport", "city": "New Delhi", "state": "Delhi", "country": "India" },
  { "icao": "KLAS", "airportName": "Harry Reid INTERNATIONAL Airport (LAS)", "city": "Las Vegas", "state": "Nevada", "country": "USA" }
]
```

- And the rows are saved with exactly those values (BR-7, BR-12).
- Note: only the first letter of each word changes. `INTERNATIONAL`, `(LAS)` and `USA` keep their capitals.

**AC-13: An ICAO that already exists rejects the whole batch**
- Given the test airports
- When `POST /admin/airports` with two items: `VABB` (new, as in AC-11) and `vobl` (already stored as `VOBL`)
- Then status is `409` with a `ProblemDetail` whose `detail` names `VOBL`.
- And no row is saved; `VABB` is not in the table either.
- And the same `409` is returned if one ICAO appears twice in the same body, in any case (for example `VABB` and `vabb`).

**AC-14: An invalid item rejects the whole batch**
- Given the test airports
- When `POST /admin/airports` with any of these bodies:

| Body | What is wrong |
|---|---|
| `[]` | Empty list |
| `[{ "icao": "VAB", ... }]` | ICAO is not 4 letters |
| `[{ "icao": "VA1B", ... }]` | ICAO has a digit |
| one item with `"city": "   "` | City is blank |
| one item with no `airportName` | Name is missing |
| one item with no `country` | Country is missing |
| one item with a `city` of 65 characters | Longer than `city VARCHAR(64)` |
| 101 items | More than the default batch limit of 100 (BR-8) |

- Then status is `400` with a `ProblemDetail`.
- And no row is saved.
- Note: `state` may be missing or `null`; that is valid.

**AC-15: The batch limit comes from config**
- Given the app runs with `ams.airport.bulk-max-size=2`
- When `POST /admin/airports` with 3 valid new airports
- Then status is `400` with a `ProblemDetail` whose `detail` is `Batch has 3 airports; the limit is 2`.
- And `POST` with 2 valid new airports returns `201`.

### Update (admin)

**AC-16: Update changes the details but not the operational flag**
- Given the test airports, and `EGLC` was deleted as in AC-7 (so it is switched off)
- When `PUT /admin/airports/EGLC` with this body:

```json
{ "airportName": "london city   airport", "city": "london", "state": "england", "country": "united kingdom" }
```

- Then status is `200` and the body is:

```json
{ "icao": "EGLC", "airportName": "London City Airport", "city": "London", "state": "England", "country": "United Kingdom" }
```

- And the row still has `is_operational = false`.
- And a body that includes `"isOperational": true` is ignored for that field: the flag stays `false`.

**AC-17: Update with an invalid body**
- Given the test airports
- When `PUT /admin/airports/VOBL` with `"city": ""`, or with `airportName` missing
- Then status is `400` with a `ProblemDetail`, and the row is unchanged.

### Unknown or malformed ICAO (admin)

**AC-18: Admin calls on an unknown ICAO return 404**
- Given the test airports (no airport `ZZZZ`)
- When any of `PUT /admin/airports/ZZZZ`, `PUT /admin/airports/ZZZZ/operational`, `DELETE /admin/airports/ZZZZ`
- Then status is `404` with a `ProblemDetail` whose `detail` is `Airport ZZZZ not found`.

**AC-19: A malformed ICAO in the path returns 400**
- When `DELETE /admin/airports/VOB` or `PUT /admin/airports/12AB/operational`
- Then status is `400` with a `ProblemDetail` whose `detail` is `ICAO must be 4 letters: VOB` (or `12AB`).

## 4. API contract

There are two controllers.
`AirportController` serves `/airports` and is public.
`AirportAdminController` serves `/admin/airports` and is for admins; a later spec puts it behind security.
JSON field names are camelCase.

### Airport response shape

Used by every endpoint that returns a body.

| Field | Type | Source column | Notes |
|---|---|---|---|
| `icao` | string | `airport.id` | Always 4 upper-case letters. The column is `CHAR(4)`, so the entity must map it as `CHAR`. |
| `airportName` | string | `airport.name` | As stored. |
| `city` | string | `airport.city` | As stored. |
| `state` | string or `null` | `airport.state` | `null` when not stored. |
| `country` | string | `airport.country` | As stored. |

`is_operational` is not in the response.

### GET /airports (public)

| Name | In | Type | Required | Rules | Example |
|---|---|---|---|---|---|
| `city` | query | string | No (missing gives `[]`) | Trimmed, spaces collapsed. Exact match, any case. | `London` |
| `state` | query | string | No | Trimmed, spaces collapsed. Blank is the same as missing. Exact match, any case. | `England` |
| `country` | query | string | No | Trimmed, spaces collapsed. Blank is the same as missing. Exact match, any case. | `United Kingdom` |

Success: `200`, body is a JSON array of airports (may be `[]`).

Errors: none. Every input returns `200`.

### POST /admin/airports

Body: a JSON array of 1 to `ams.airport.bulk-max-size` items (default 100).

| Field | Type | Required | Rules (applied after normalising, BR-12) | Example |
|---|---|---|---|---|
| `icao` | string | Yes | Trimmed, then upper-cased. Must match `^[A-Z]{4}$`. | `VABB` |
| `airportName` | string | Yes | Not blank. Max 128 characters. | `Chhatrapati Shivaji Maharaj International Airport` |
| `city` | string | Yes | Not blank. Max 64 characters. | `Mumbai` |
| `state` | string | No | Max 64 characters. Blank is saved as `null`. | `Maharashtra` |
| `country` | string | Yes | Not blank. Max 64 characters. | `India` |

Success: `201`, body is the array of saved airports, in request order.

### PUT /admin/airports/{icao}

Path `icao`: 4 letters, any case (upper-cased before lookup).

Body: one object with `airportName`, `city`, `state`, `country`, with the same rules and normalising as one POST item.
It replaces all four fields. Sending no `state`, or `"state": null`, clears the state.

Success: `200`, body is the updated airport.

### PUT /admin/airports/{icao}/operational

Path `icao`: as above. No body.

Success: `204`, no body.

### DELETE /admin/airports/{icao}

Path `icao`: as above. No body.

Success: `200`, no body.

### Error responses

All errors are RFC 7807 `ProblemDetail`.

| When | Endpoint | Status | `title` | `detail` example |
|---|---|---|---|---|
| Body fails validation, or the list is empty | POST, PUT update | `400` | `Bad Request` | `Invalid request content.` (Spring default is fine) |
| More items than `ams.airport.bulk-max-size` | POST | `400` | `Bad Request` | `Batch has 101 airports; the limit is 100` |
| Path `icao` is not 4 letters | PUT, DELETE | `400` | `Bad Request` | `ICAO must be 4 letters: VOB` |
| ICAO not found | PUT, DELETE | `404` | `Not Found` | `Airport ZZZZ not found` |
| ICAO already exists, or repeated in the same body | POST | `409` | `Conflict` | `Airports already exist: VOBL` |

```json
{
  "type": "about:blank",
  "title": "Not Found",
  "status": 404,
  "detail": "Airport ZZZZ not found",
  "instance": "/admin/airports/ZZZZ"
}
```

## 5. Data

**Tables read:** `airport` (`id`, `name`, `city`, `state`, `country`, `is_operational`)

**Tables written:** `airport`

**Migration:** change `V1__init_tables.sql` in place. No V2.
This is a one-time exception to the "never edit an applied migration" rule, because the project has no real data yet.
The `airport` table in V1 must end up like this:

```sql
CREATE TABLE airport
(
    id             CHAR(4) PRIMARY KEY,          -- ICAO code (e.g. VOBL)
    name           VARCHAR(128) NOT NULL,
    city           VARCHAR(64)  NOT NULL,
    state          VARCHAR(64),
    country        VARCHAR(64)  NOT NULL,
    is_operational BOOLEAN      NOT NULL DEFAULT TRUE  -- false = soft deleted
);

-- Search compares lower-case values, so the index is on the lower-case values.
-- A plain index on (city, state, country) is not used by lower(city) = ?.
CREATE INDEX idx_airport_city_state_country
    ON airport (lower(city), lower(state), lower(country));
```

Done on 2026-12-06: V1 has this table and index, and the local `flightdb` was reset (empty, no `flyway_schema_history`).
Flyway runs the new V1 on the next start of the app or the tests.
The reset steps are in `airline-management-service/HELP.md`, section "SQL".

**Column types to watch:**

- `airport.id` is `CHAR(4)`. Map it with `@JdbcTypeCode(SqlTypes.CHAR)` and `columnDefinition = "char(4)"`.
- `is_operational` is `BOOLEAN NOT NULL`. Map it as `boolean`, not `Boolean`.

**Test data:** inserted by the tests, not by a seed migration. Each test starts from these rows and leaves the table as it found it (for example, `@Transactional` rollback, or delete in `@AfterEach`).

| `id` | `name` | `city` | `state` | `country` | `is_operational` |
|---|---|---|---|---|---|
| `VOBL` | Kempegowda International Airport | Bengaluru | Karnataka | India | `true` |
| `EGLL` | Heathrow Airport | London | England | United Kingdom | `true` |
| `EGLC` | London City Airport | London | England | United Kingdom | `true` |
| `CYXU` | London International Airport | London | Ontario | Canada | `true` |

Two cities named London, in two countries, are there on purpose. They test narrowing (AC-3, AC-4) and sort order (AC-1).

## 6. Business rules

- BR-1: City, state and country are matched as whole values with no regard to case. `london` matches `London`. `Lon` does not match `London`.
- BR-2: Search inputs are trimmed, and each run of spaces is collapsed to one space. A blank `state` or `country` is treated as not given. A missing or blank `city` returns `[]` without calling the database.
- BR-3: If `state` is given, an airport whose stored `state` is `NULL` does not match. If `state` is not given, airports match whatever their state is. The same applies to `country`.
- BR-4: Search returns only airports with `is_operational = true`.
- BR-5: Search results are sorted by country, then state, then city, then airport name, all ascending and ignoring case. Airports with no state come last within their country. ICAO is the final tie-break, so the order is always the same.
- BR-6: Only the comparison uses lower case. Stored values are returned as stored.
- BR-7: An ICAO from a path or a body is trimmed and upper-cased, then must match `^[A-Z]{4}$`. Stored ICAOs are therefore always upper case, so comparing upper-cased ICAOs is the same as comparing them with `lower()`. Look them up by `id` so the primary key index is used; `lower(id) = ?` would skip it.
- BR-8: `POST /admin/airports` is all-or-nothing: one transaction for the whole list. It allows at most `ams.airport.bulk-max-size` items (default 100). If any item is invalid, or the list is too long, it returns `400`. If any ICAO exists already or appears twice in the list, it returns `409` and names every such ICAO.
- BR-9: Airports added by `POST` are operational (`is_operational = true`).
- BR-10: `PUT /admin/airports/{icao}` never changes `is_operational`. It works on switched-off airports too, so an admin can fix their details.
- BR-11: `DELETE` and `PUT .../operational` are idempotent. Calling them again gives the same status and leaves the flag as it is.
- BR-12: Before saving, `POST` and `PUT /admin/airports/{icao}` normalise `airportName`, `city`, `state` and `country`:
  1. Trim the value.
  2. Collapse each run of spaces to one space.
  3. Upper-case the first character of each word. A word is the text between spaces. If the first character is not a letter (for example `(`), the word is left as it is.
  4. Leave every other character as typed.

  For example, `"  new    delhi "` becomes `"New Delhi"`, `"UNITED kingdom"` becomes `"UNITED Kingdom"`, and `"mcCarran"` becomes `"McCarran"`.

## 7. Design notes

**Before you start:**

- Move `AirlineManagementServiceApplicationTests` to package `com.nr.ams` (a known issue in `CLAUDE.md`).
- The Maven wrapper (`.mvn/wrapper/maven-wrapper.properties`) is present locally. Don't change it.
- V1 and the local database are already done (section 5). Do not edit V1 again.

| Layer | Class | Responsibility |
|---|---|---|
| Controller | `com.nr.ams.controller.AirportController` | `GET /airports`. No logic beyond mapping. |
| Controller | `com.nr.ams.controller.AirportAdminController` | The four `/admin/airports` endpoints. Validates the request body (`@Valid`) and the path ICAO. No logic beyond mapping. |
| Controller advice | `com.nr.ams.controller.ApiExceptionHandler` | `@RestControllerAdvice` that turns `AirportNotFoundException` into `404`, `DuplicateAirportException` into `409`, and `BatchTooLargeException` / `InvalidIcaoException` into `400`, as `ProblemDetail`. |
| Service | `com.nr.ams.service.AirportInfoService` | Prepares search inputs (BR-2). Normalises and checks the path ICAO (BR-7); request bodies arrive already normalised (see below). Owns the transactions. Checks the batch limit and duplicates before saving (BR-8). Converts entities to DTOs inside the transaction, because OSIV is off. |
| Helper | `com.nr.ams.service.TextNormalizer` | Pure static functions for BR-2, BR-7 and BR-12, used by the service and by the request records. Easy to unit test. |
| Config | `com.nr.ams.config.AirportProperties` | `@ConfigurationProperties("ams.airport")` record with `bulkMaxSize`. |
| Repository | `com.nr.ams.repository.AirportInfoRepository` | `JpaRepository<Airport, String>`. One `@Query` for the search, with the filter and sort from BR-1 to BR-5. |
| Entity | `com.nr.ams.entity.Airport` | Maps `airport`. See "Column types to watch" in section 5. |
| DTOs | `com.nr.ams.dto.AirportResponse`, `AirportCreateRequest`, `AirportUpdateRequest` | Java records with Bean Validation annotations on the request records. |
| Exceptions | `com.nr.ams.service.AirportNotFoundException`, `DuplicateAirportException`, `BatchTooLargeException`, `InvalidIcaoException` | Thrown by the service. |

**Normalise inside the request records, not in the service.**
The section 4 rules apply after normalising, but `@Valid` runs in the controller, before the service.
For example, `@Pattern("^[A-Z]{4}$")` would reject `" vidp "` in AC-12 before the service could upper-case it.
So `AirportCreateRequest` and `AirportUpdateRequest` normalise their own fields in the record's compact constructor, by calling `TextNormalizer` (BR-7, BR-12).
Jackson calls that constructor while it reads the body, so validation then checks the normalised values.

```java
public record AirportCreateRequest(
        @NotBlank @Pattern(regexp = "^[A-Z]{4}$") String icao,
        @NotBlank @Size(max = 128) String airportName,
        @NotBlank @Size(max = 64) String city,
        @Size(max = 64) String state,
        @NotBlank @Size(max = 64) String country) {

    /** Normalises every field before Bean Validation runs (BR-7, BR-12). */
    public AirportCreateRequest {
        icao = TextNormalizer.icao(icao);
        airportName = TextNormalizer.name(airportName);
        city = TextNormalizer.name(city);
        state = TextNormalizer.nameOrNull(state);
        country = TextNormalizer.name(country);
    }
}
```

**Insert must not overwrite.**
The ICAO is the `@Id`, and it is set by the caller, not generated.
For an entity like that, Spring Data's `save()` calls `merge()`, which silently updates an existing row instead of failing.
So `Airport` implements `Persistable<String>` with an `isNew` flag (true for entities built for `POST`, false once loaded or persisted, for example via `@PostLoad` / `@PostPersist`), so `save()` calls `persist()`.

**Two POSTs at the same time.**
Both can pass the duplicate check, and then one fails on the primary key.
Catch `DataIntegrityViolationException` from the batch save, and return the same `409` as BR-8.

**Why the batch limit is checked in the service:** `@Size(max = ...)` needs a constant, so it cannot read the config value. The service checks the size and throws `BatchTooLargeException`.

**Search query sketch** (JPQL; the service passes lower-case values, or `null` for a missing state or country):

```sql
SELECT a FROM Airport a
WHERE a.operational = true
  AND lower(a.city) = :city
  AND (:state IS NULL OR lower(a.state) = :state)
  AND (:country IS NULL OR lower(a.country) = :country)
ORDER BY lower(a.country), lower(a.state) NULLS LAST, lower(a.city), lower(a.name), a.id
```

Careful: if you write this as a native query, Postgres can fail with "could not determine data type of parameter" for a `null` parameter. Use JPQL, or cast the parameter (`CAST(:state AS text)`).

**Config or dependency changes:**

- Add `spring-boot-starter-validation` to `pom.xml` for `@Valid`, `@NotBlank`, `@Size` and `@Pattern`.
- Add to `application.yaml`, following the env-var pattern:

```yaml
ams:
  airport:
    bulk-max-size: ${AMS_AIRPORT_BULK_MAX_SIZE:100}   # max airports in one POST /admin/airports
```

## 8. Test plan

| AC / BR | Test class | Test method | Type |
|---|---|---|---|
| AC-1, BR-5 | `AirportControllerIntegrationTest` | `searchByCity_returnsAllAirportsSorted` | `@SpringBootTest` + MockMvc + Postgres |
| AC-2 | `AirportControllerIntegrationTest` | `searchByCity_singleAirport` | `@SpringBootTest` + MockMvc + Postgres |
| AC-3 | `AirportControllerIntegrationTest` | `searchByCityAndState_narrowsResult` | `@SpringBootTest` + MockMvc + Postgres |
| AC-4 | `AirportControllerIntegrationTest` | `searchByCityStateCountry_narrowsResult` | `@SpringBootTest` + MockMvc + Postgres |
| AC-5, BR-1, BR-2, BR-6 | `AirportControllerIntegrationTest` | `search_ignoresCaseAndExtraSpaces_returnsStoredValues` | `@SpringBootTest` + MockMvc + Postgres |
| AC-6, BR-2, BR-3 | `AirportControllerIntegrationTest` | `search_noMatch_returnsEmptyList` (parameterised over the AC-6 table) | `@SpringBootTest` + MockMvc + Postgres |
| AC-7 | `AirportAdminControllerIntegrationTest` | `delete_setsNotOperational_keepsRow` | `@SpringBootTest` + MockMvc + Postgres |
| AC-8, BR-4 | `AirportAdminControllerIntegrationTest` | `deletedAirport_isNotReturnedBySearch` | `@SpringBootTest` + MockMvc + Postgres |
| AC-9 | `AirportAdminControllerIntegrationTest` | `setOperational_makesAirportSearchable` | `@SpringBootTest` + MockMvc + Postgres |
| AC-10, BR-11 | `AirportAdminControllerIntegrationTest` | `deleteAndSetOperational_areIdempotent` | `@SpringBootTest` + MockMvc + Postgres |
| AC-11, BR-9 | `AirportAdminControllerIntegrationTest` | `bulkAdd_savesAllAsOperational` | `@SpringBootTest` + MockMvc + Postgres |
| AC-12, BR-7, BR-12 | `AirportAdminControllerIntegrationTest` | `bulkAdd_normalisesTextAndIcao` | `@SpringBootTest` + MockMvc + Postgres |
| AC-13, BR-8 | `AirportAdminControllerIntegrationTest` | `bulkAdd_existingOrRepeatedIcao_returns409_savesNothing` | `@SpringBootTest` + MockMvc + Postgres |
| AC-14, BR-8 | `AirportAdminControllerIntegrationTest` | `bulkAdd_invalidItem_returns400_savesNothing` (parameterised over the AC-14 table) | `@SpringBootTest` + MockMvc + Postgres |
| AC-15, BR-8 | `AirportAdminBatchLimitIntegrationTest` | `bulkAdd_overConfiguredLimit_returns400` | `@SpringBootTest(properties = "ams.airport.bulk-max-size=2")` + MockMvc + Postgres |
| AC-16, BR-10, BR-12 | `AirportAdminControllerIntegrationTest` | `update_normalisesDetails_keepsOperationalFlag` | `@SpringBootTest` + MockMvc + Postgres |
| AC-17 | `AirportAdminControllerIntegrationTest` | `update_invalidBody_returns400` | `@SpringBootTest` + MockMvc + Postgres |
| AC-18 | `AirportAdminControllerIntegrationTest` | `adminCalls_unknownIcao_return404` | `@SpringBootTest` + MockMvc + Postgres |
| AC-19, BR-7 | `AirportAdminControllerIntegrationTest` | `adminCalls_malformedIcao_return400` | `@SpringBootTest` + MockMvc + Postgres |
| BR-1, BR-3, BR-4, BR-5 | `AirportInfoRepositoryTest` | one test per rule | `@DataJpaTest` + `@AutoConfigureTestDatabase(replace = NONE)` + Postgres |
| BR-2, BR-12 | `TextNormalizerTest` | trim, collapse spaces, capitalise the first letter of each word, keep other letters as typed, word starting with a non-letter, blank and `null` input | Unit |
| BR-2, BR-7, BR-8 | `AirportInfoServiceTest` | blank city skips the repository, ICAO upper-casing, batch limit, duplicate detection | Unit (Mockito) |

All test classes live in the same package as the class under test (for example `src/test/java/com/nr/ams/controller/AirportAdminControllerIntegrationTest.java`).
`AirportAdminBatchLimitIntegrationTest` is its own class because a different property value starts a separate Spring context.

## 9. Open questions

None. All questions are answered.

**Resolved on 2026-12-06**

- Q1. Migration: keep everything in V1 and reset the local database (section 5).
- Q2. Store values as entered; use `lower()` only for comparison (BR-6).
- Q3. An existing ICAO in a `POST` rejects the whole batch with `409` (BR-8).
- Q4. Batch limit is 100, and it is configurable (`ams.airport.bulk-max-size`, AC-15).
- Q5. Two controllers: public `AirportController` and admin `AirportAdminController` (section 4).
- Q6. Normalising capitalises the first letter of each word and keeps the other letters as typed (BR-12, AC-12).
- Q7. `PUT /admin/airports/{icao}` uses the same normalising as `POST` (BR-12, AC-16).
- Q8. `DELETE` returns `200` with no body (AC-7, AC-10).
- Q9. Admin base path is `/admin/airports` (from `scenarios.md`).

## 10. Definition of done

- [x] Every AC and BR has a passing test listed in section 8.
- [x] `./mvnw test` passes with JDK 25, and the real output is pasted in the hand-back.
- [x] `V1__init_tables.sql` has the `airport` table and index from section 5, and the local database was reset once.
- [x] Errors are ProblemDetail and match section 4.
- [x] `ams.airport.bulk-max-size` reads from `AMS_AIRPORT_BULK_MAX_SIZE` with a default of 100.
- [x] The spec is updated if the code had to differ from it, and Status is set to Done.

## 11. Changelog

| Date | Change |
|---|---|
| 2026-12-05 | Created (draft by user) |
| 2026-12-06 | Filled from `scenarios.md` `## Fetch-Airport-Info`: ACs for all five endpoints, API contract, migration, business rules, test plan, open questions |
| 2026-12-06 | Applied the answers to Q1–Q5 and the `scenarios.md` update: changes go in V1 plus a one-time database reset; two controllers with admin under `/admin/airports`; text normalised on POST and PUT; batch limit configurable; `DELETE` returns the airport. Added AC-12 (normalising) and AC-15 (config limit). Opened Q6–Q9. |
| 2026-12-06 | Applied the answers to Q6–Q9: capitalise the first letter of each word and keep the rest as typed; `PUT` normalises too; `DELETE` returns `200` with no body; admin path is `/admin/airports`. No open questions left. |
| 2026-12-06 | Pre-start check: V1 and the database reset are done. Design notes now say to normalise in the request records (so `@Valid` sees normalised values), to stop `save()` from overwriting an existing ICAO, and to map a concurrent primary-key clash to `409`. |
| 2026-12-06 | Renamed `*IT` test classes to `*IntegrationTest`: Surefire only picks up `*Test`, `*Tests` and `*TestCase` by default, so `./mvnw test` would have skipped them. |
| 2026-12-06 | Implemented. Status Done. Code notes: a concurrent primary-key clash returns `409` naming every ICAO in the batch (the transaction is aborted, so the exact clashing ICAO cannot be re-queried). `ApiExceptionHandler` sets `instance` itself. Added extra tests `bulkAdd_missingState_isValid` and a repository test for the null-state sort. |
