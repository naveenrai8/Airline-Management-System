# SPEC-001: Fetch-Airport-Info

| Field | Value |
|---|---|
| Status | Done |
| Project | `airline-management-service` |
| Scenario | `scenarios.md` → `## Fetch-Airport-Info` |
| Depends on | None (but see "Before you start" in section 7) |
| Last updated | 2026-12-13 |

## 1. Goal

A user can find the airports in a city by typing the city name, which is easier to remember than an ICAO code.
The user can also give the state and the country to narrow the result.
Admins can add airports in bulk, fix an airport's details, and switch an airport off and on again without deleting it.
Two admin changes to the same airport at the same moment never silently overwrite each other.

## 2. Scope

**In scope**

- Public, in `AirportController`: `GET /airports` to search by city, with optional state and country.
- Admin, in `AirportAdminController`, under `/admin/airports`:
  - `POST /admin/airports` to add many airports in one call, with name and place normalised.
  - `PUT /admin/airports/{icao}` to update an airport's name, city, state and country.
  - `PUT /admin/airports/{icao}/operational` to switch an airport back on.
  - `DELETE /admin/airports/{icao}` to switch an airport off (soft delete).
  - `GET /admin/airports/{icao}` to load one airport, with its `ETag`, for an edit form.
- A configurable batch limit for `POST`, default 100, in `application.yaml`.
- Optimistic locking on the three admin changes (`PUT`, `PUT .../operational`, `DELETE`), using a new internal `version` column (`V2__airport_version.sql`) and a required `If-Match` header (BR-13).
- Tests run against a throw-away Postgres started by Testcontainers, so they never touch the rows in `flightdb` (section 5).

**Out of scope**

- Spelling correction of city, state or country (for example, `Bangalore` does not find `Bengaluru`).
- Search by prefix of city, state or country (for example, `Ben` does not find `Bengaluru`).
- Authentication and authorisation. The admin endpoints are open for now. They sit under `/admin/...` so a later spec can protect them with one rule.
- Terminals, gates and routes of an airport.
- Hard delete of an airport.
- `If-None-Match` and `304 Not Modified` (caching) as a feature. `ETag` is only for the admin change check.
  Note: Spring answers `304` with an empty body by itself on `GET /admin/airports/{icao}` when `If-None-Match` matches the ETag or is `*`, because the response has an `ETag`. This is accepted (standard HTTP, harmless). It is not tested and clients should not rely on it.
- A real `ams.airport.etag-secret` in Compose or any shared environment. Compose uses the laptop default for now, which is public in the repo. The security spec (which protects `/admin/**`) sets a real secret through `.env` and adds a minimum length.
- An `ETag` on the public `GET /airports` or on the `POST` response. A list has many airports, and one header can hold only one token.
- `If-Match: *` or a list of ETags. Only one ETag issued by this server matches (BR-13).

## 3. Acceptance criteria

All ACs start from the test airports listed in section 5 ("Test data"), unless the AC says otherwise.

To keep the ACs short, an airport in a response is written as its ICAO code (for example `[CYXU, EGLL]`), in the order it must appear.
The full shape of an airport is in section 4.

"The body is" means the whole body is compared, every field of every item. A check like "contains `VOBL`" is not enough.

Every admin change in the ACs (`PUT /admin/airports/{icao}`, `PUT .../operational`, `DELETE`) sends `If-Match` with the airport's current ETag, unless the AC says otherwise.
The test gets that ETag from `GET /admin/airports/{icao}`, or from the `ETag` header of the previous change (BR-13).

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
- And `country` = `United   Kingdom` (three spaces) with `city=London` returns `[EGLL, EGLC]` (BR-2).
- And `city` = `London` followed by a non-breaking space (U+00A0) returns `[CYXU, EGLL, EGLC]` (BR-2).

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
| `city` = two spaces | City is only spaces |
| `city` = one non-breaking space (U+00A0) | City is only white space |

- Then status is `200` and the body is `[]` for each one.

**AC-20: Search compares case the same way on both sides**
- Given the test airports (they include `LTFM`, city `İstanbul`, with a dotted capital `İ`)
- When `GET /airports?city=İstanbul`
- Then status is `200` and the body is:

```json
[
  { "icao": "LTFM", "airportName": "İstanbul Airport", "city": "İstanbul", "state": null, "country": "Türkiye" }
]
```

- Why: Java and Postgres lower-case `İ` differently. If the input is lower-cased in Java and the column in Postgres, the two never match. Both sides must use Postgres `lower()` (BR-1).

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
- When `DELETE /admin/airports/EGLC` is called again, with the ETag from the first `DELETE`'s response
- Then status is `200` with no body, the row still has `is_operational = false`, and the `ETag` header is the same as the one sent (nothing changed).
- And `PUT /admin/airports/EGLL/operational` on an airport that is already on returns `204`, changes nothing, and returns the same ETag.
- And when one call is repeated, the status of **each** call is checked, not only the last one.
- Note: repeating with the ETag from **before** the first `DELETE` returns `412`, because the first `DELETE` changed the airport (AC-30).

**AC-21: The path ICAO may be in any case**
- Given the test airports
- When `DELETE /admin/airports/eglc`
- Then status is `200`, and the row `EGLC` has `is_operational = false`.
- And `PUT /admin/airports/eglc/operational` returns `204`, and the row is on again.
- And `PUT /admin/airports/vobl` with a valid body returns `200` with `"icao": "VOBL"`.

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

- Then status is `201` and the body is exactly the request body above, in the same order.
- And each row's `name`, `city`, `state` and `country` equal the values above, with `is_operational = true`.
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

- And every column of both rows (`id`, `name`, `city`, `state`, `country`) has exactly those values (BR-7, BR-12).
- Note: only the first letter of each word changes. `INTERNATIONAL`, `(LAS)` and `USA` keep their capitals.

**AC-13: An ICAO that already exists rejects the whole batch**
- Given the test airports
- When `POST /admin/airports` with two items: `VABB` (new, as in AC-11) and `vobl` (already stored as `VOBL`)
- Then status is `409` with a `ProblemDetail` whose `detail` is exactly `Airports already exist: VOBL`.
- And no row is saved; `VABB` is not in the table either.
- And with three items `VABB`, `vobl`, `egll`, the `detail` is exactly `Airports already exist: EGLL, VOBL` (BR-8: sorted A to Z).
- And with `VABB` and `vabb` in the same body, status is `409` and the `detail` is exactly `Airports already exist: VABB`.

**AC-14: An invalid item rejects the whole batch**
- Given the test airports
- When `POST /admin/airports` with any of these bodies:

| Body | What is wrong |
|---|---|
| `[]` | Empty list |
| `[null]` | The only item is `null` |
| `[{ valid VABB item }, null]` | One item is `null` |
| `[{ "icao": "VAB", ... }]` | ICAO is not 4 letters |
| `[{ "icao": "VA1B", ... }]` | ICAO has a digit |
| one item with `"city": "   "` | City is blank |
| one item with no `airportName` | Name is missing |
| one item with no `country` | Country is missing |
| one item with a `city` of 65 characters | Longer than `city VARCHAR(64)` |
| 101 items | More than the default batch limit of 100 (BR-8) |

- Then status is `400` with a `ProblemDetail`.
- And for 101 items the `detail` is exactly `Batch has 101 airports; the limit is 100`.
- And no row is saved (check the ICAOs in the body; for example `VABB` is not in the table).
- Note: `state` may be missing or `null`; that is valid.

**AC-15: The batch limit comes from config**
- Given the app runs with `ams.airport.bulk-max-size=2`
- When `POST /admin/airports` with 3 valid new airports
- Then status is `400` with a `ProblemDetail` whose `detail` is `Batch has 3 airports; the limit is 2`.
- And `POST` with 2 valid new airports returns `201`.

**AC-27: The airport config is checked at start-up**
- Given `ams.airport.bulk-max-size=0` (or a negative number), or a blank `ams.airport.etag-secret`
- When the app starts
- Then start-up fails with a binding or validation error that names the bad key.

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

- And the row's columns have those values, and it still has `is_operational = false`.
- And a body that includes `"isOperational": true` is ignored for that field: the flag stays `false`.

**AC-17: Update with an invalid body**
- Given the test airports
- When `PUT /admin/airports/VOBL` with `"city": ""`, or with `airportName` missing
- Then status is `400` with a `ProblemDetail`, and the row is unchanged.

**AC-22: Update without a state clears the state**
- Given the test airports (`VOBL` has state `Karnataka`)
- When `PUT /admin/airports/VOBL` with `airportName`, `city` and `country` and no `state` field
- Then status is `200`, the body has `"state": null`, and the row's `state` is `NULL`.
- And the same happens with `"state": null` and with `"state": "   "`.

### Unknown or malformed ICAO (admin)

**AC-18: Admin calls on an unknown ICAO return 404**
- Given the test airports (no airport `ZZZZ`)
- When any of `GET /admin/airports/ZZZZ`, or `PUT /admin/airports/ZZZZ`, `PUT /admin/airports/ZZZZ/operational`, `DELETE /admin/airports/ZZZZ` with `If-Match: "anything"`
- Then status is `404` with a `ProblemDetail` whose `detail` is `Airport ZZZZ not found`.

**AC-19: A malformed ICAO in the path returns 400**
- When `DELETE /admin/airports/VOB` or `PUT /admin/airports/12AB/operational`
- Then status is `400` with a `ProblemDetail` whose `detail` is `ICAO must be 4 letters: VOB` (or `12AB`).

**AC-23: An ICAO must be 4 plain letters A to Z**
- Given the test airports
- When an ICAO with a non-ASCII letter is sent, in the path or in a `POST` body item:

| ICAO sent | Why it is rejected |
|---|---|
| `aßb` | `ß` is not A to Z. Java upper-cases it to `SS`, which would wrongly give `ASSB`. |
| `ıstn` | Dotless `ı` is not A to Z. Java upper-cases it to `I`, which would wrongly give `ISTN`. |
| `VO`, NBSP, `BL` | White space inside the code. |

- Then status is `400` with a `ProblemDetail`, and no row is saved or changed.
- And for the path, the `detail` is `ICAO must be 4 letters: ` followed by the value as sent, after trimming (for example `ICAO must be 4 letters: aßb`).
- And an ICAO with a non-breaking space before and after (`NBSP vobl NBSP`) is trimmed and accepted: `DELETE` on it switches `VOBL` off (BR-7).

### Optimistic locking (admin)

**AC-28: Load one airport for editing**
- Given the test airports, and `EGLC` was deleted as in AC-7 (switched-off airports can be loaded too)
- When `GET /admin/airports/eglc`
- Then status is `200`, the body is the `EGLC` airport in the section 4 shape, and the `ETag` header holds a quoted token, for example `"q3R9...x0"`.
- And calling it again without any change returns the same `ETag`.
- And `GET /admin/airports/VOB` returns `400` (`ICAO must be 4 letters: VOB`).

**AC-29: An admin change without If-Match is refused**
- Given the test airports
- When `PUT /admin/airports/EGLC` (valid body), `PUT /admin/airports/EGLC/operational` or `DELETE /admin/airports/EGLC` is sent with no `If-Match` header, or with a blank one
- Then status is `428` with a `ProblemDetail` whose `detail` is `If-Match header is required`.
- And the row is unchanged (same values, same `version`).

**AC-30: A stale or wrong ETag is refused (the form scenario)**
- Given admin A ran `GET /admin/airports/EGLC` and holds its ETag, `T1`
- And admin B then ran `PUT /admin/airports/EGLC` with `If-Match: T1` and a new `airportName`, which returned `200`
- When admin A sends `PUT /admin/airports/EGLC` with `If-Match: T1` and another `airportName`
- Then status is `412` with a `ProblemDetail` whose `detail` is `Airport EGLC was changed by another request. Reload it and try again.`
- And the row keeps admin B's values.
- And `DELETE /admin/airports/EGLC` and `PUT /admin/airports/EGLC/operational` with `If-Match: T1` also return that `412`, and change nothing.
- And these `If-Match` values also return `412` on `EGLC`: `*`, `"not-a-real-token"`, the current ETag of `VOBL`, and the current ETag of `EGLC` written without its quotes.

**AC-31: Each successful change returns the new ETag**
- Given the test airports, and the current ETag `T1` of `EGLC`
- When `PUT /admin/airports/EGLC` with `If-Match: T1` and a new `airportName`
- Then status is `200`, and the `ETag` header is a new token `T2`, different from `T1`.
- And `T2` equals the `ETag` that `GET /admin/airports/EGLC` now returns.
- And `DELETE` (status `200`) and `PUT .../operational` (status `204`) also return the new `ETag` header.

**AC-24: Clients never see the version**
- Given the test airports
- When any endpoint returns an airport (`GET /airports`, `GET /admin/airports/{icao}`, `POST`, `PUT /admin/airports/{icao}`)
- Then each airport in the body has exactly the 5 fields of section 4: no `version`, no `operational`.
- And a `POST` item or `PUT` body that includes `"version": 99` is accepted, and the field is ignored: the stored `version` is not `99`.
- And the ETag does not show the version: it is a keyed hash, so the same airport and version give a different token when the secret is different (unit test, BR-13).

**AC-25: A real change bumps the version; a call that changes nothing writes nothing**
- Given the test airports (each row has `version = 0`)
- Then, reading the `version` column directly in the test, and sending the current ETag each time:

| Call | Result | `version` after |
|---|---|---|
| `POST` of `VABB` | `201` | `0` |
| `PUT /admin/airports/VOBL` with a new `airportName` | `200` | `1` |
| `PUT /admin/airports/VOBL` again with the same body | `200` | still `1` |
| `DELETE /admin/airports/EGLC` | `200` | `1` |
| `DELETE /admin/airports/EGLC` again | `200` | still `1` |
| `PUT /admin/airports/EGLL/operational` (already on) | `204` | still `0` |

**AC-26: A change made by someone else between the service's read and write returns 412**
- This is the case AC-30 cannot catch: two requests with the same, correct ETag arrive at almost the same moment, so both pass the ETag check.
- Given the service has read `EGLC` (call 1) with `version = 0`, and before it writes, another transaction commits a change to `EGLC` and bumps its version
- When the service then writes (call 2), with the ETag for `EGLC` version `0`, for any of:
  - `update("EGLC", <ETag>, <new details>)`
  - `setOperational("EGLC", false, <ETag>)` (`DELETE`), with `EGLC` on at the start
  - `setOperational("EGLC", true, <ETag>)` (`PUT .../operational`), with `EGLC` off at the start
- Then it throws `AirportChangedException` with the message `Airport EGLC was changed by another request. Reload it and try again.`
- And the row keeps the other transaction's values; nothing from the failed call is saved.
- And over HTTP, that exception gives `412` with a `ProblemDetail`: `title` `Precondition Failed`, that `detail`, and `instance` the request path.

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

`is_operational` and `version` are not in the response, and no request reads them.

### GET /airports (public)

| Name | In | Type | Required | Rules | Example |
|---|---|---|---|---|---|
| `city` | query | string | No (missing gives `[]`) | Trimmed, white space collapsed (BR-2). Exact match, any case. | `London` |
| `state` | query | string | No | Trimmed, white space collapsed. Blank is the same as missing. Exact match, any case. | `England` |
| `country` | query | string | No | Trimmed, white space collapsed. Blank is the same as missing. Exact match, any case. | `United Kingdom` |

Success: `200`, body is a JSON array of airports (may be `[]`).

Errors: none. Every input returns `200`.

### POST /admin/airports

Body: a JSON array of 1 to `ams.airport.bulk-max-size` items (default 100). No item may be `null`.

| Field | Type | Required | Rules (applied after normalising, BR-12) | Example |
|---|---|---|---|---|
| `icao` | string | Yes | Trimmed, then must be 4 letters A to Z in any case, then upper-cased (BR-7). | `VABB` |
| `airportName` | string | Yes | Not blank. Max 128 characters. | `Chhatrapati Shivaji Maharaj International Airport` |
| `city` | string | Yes | Not blank. Max 64 characters. | `Mumbai` |
| `state` | string | No | Max 64 characters. Blank is saved as `null`. | `Maharashtra` |
| `country` | string | Yes | Not blank. Max 64 characters. | `India` |

Success: `201`, body is the array of saved airports, in request order.

### ETag and If-Match (admin)

- **`ETag`** is a response header. It holds an opaque token, a short quoted string with no meaning to the client, that stands for one version of one airport (BR-13). Example: `ETag: "q3R9Zk2bW1...x0"`.
- **`If-Match`** is a request header. The client sends back the ETag it was given, unchanged.
- Every admin change (`PUT /admin/airports/{icao}`, `PUT .../operational`, `DELETE`) **requires** `If-Match`.
- `GET /admin/airports/{icao}` and every successful admin change return the airport's current `ETag`.

### GET /admin/airports/{icao}

Path `icao`: 4 letters A to Z, any case (BR-7).
Returns the airport whether it is on or off.

Success: `200`, body is the airport, and the `ETag` header is set.

### PUT /admin/airports/{icao}

Path `icao`: as above.
Header `If-Match`: required.

Body: one object with `airportName`, `city`, `state`, `country`, with the same rules and normalising as one POST item.
It replaces all four fields. Sending no `state`, `"state": null` or a blank `state` clears the state.

Success: `200`, body is the updated airport, and the `ETag` header is the new one.

### PUT /admin/airports/{icao}/operational

Path `icao`: as above. Header `If-Match`: required. No body.

Success: `204`, no body, and the `ETag` header is the new one.

### DELETE /admin/airports/{icao}

Path `icao`: as above. Header `If-Match`: required. No body.

Success: `200`, no body, and the `ETag` header is the new one.

### Error responses

All errors are RFC 7807 `ProblemDetail`, and every one has `instance` set to the request path, including Spring's own `400`s for validation and unreadable bodies (`ApiExceptionHandler` extends `ResponseEntityExceptionHandler` and sets it in `handleExceptionInternal`).

| When | Endpoint | Status | `title` | `detail` example |
|---|---|---|---|---|
| Body fails validation, the list is empty, or an item is `null` | POST, PUT update | `400` | `Bad Request` | `Invalid request content.` (Spring default is fine) |
| More items than `ams.airport.bulk-max-size` | POST | `400` | `Bad Request` | `Batch has 101 airports; the limit is 100` |
| Path `icao` is not 4 letters A to Z | admin GET, PUT, DELETE | `400` | `Bad Request` | `ICAO must be 4 letters: VOB` |
| `If-Match` is missing or blank | PUT, DELETE | `428` | `Precondition Required` | `If-Match header is required` |
| ICAO not found | admin GET, PUT, DELETE | `404` | `Not Found` | `Airport ZZZZ not found` |
| `If-Match` is not the airport's current ETag, or the row changed between the service's read and write (BR-13) | PUT, DELETE | `412` | `Precondition Failed` | `Airport EGLC was changed by another request. Reload it and try again.` |
| ICAO already exists, or repeated in the same body | POST | `409` | `Conflict` | `Airports already exist: EGLL, VOBL` |

When more than one error applies, the first in this order wins: `400` (body or path ICAO), `428`, `404`, `412`.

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

**Tables read:** `airport` (`id`, `name`, `city`, `state`, `country`, `is_operational`, `version`)

**Tables written:** `airport`

**Migrations:**

- `V1__init_tables.sql` was changed in place on 2026-12-06 (a one-time exception, no real data yet) and is applied. Do not edit it again.
- **New:** `V2__airport_version.sql`, written by the code agent:

```sql
-- Optimistic locking for admin changes (SPEC-001, BR-13). Internal only; never sent to clients.
ALTER TABLE airport ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
```

The plan for migrations until the first release is in `CLAUDE.md` ("Flyway owns the schema").

The `airport` table after V1 and V2:

```sql
CREATE TABLE airport
(
    id             CHAR(4) PRIMARY KEY,          -- ICAO code (e.g. VOBL)
    name           VARCHAR(128) NOT NULL,
    city           VARCHAR(64)  NOT NULL,
    state          VARCHAR(64),
    country        VARCHAR(64)  NOT NULL,
    is_operational BOOLEAN      NOT NULL DEFAULT TRUE,  -- false = soft deleted
    version        BIGINT       NOT NULL DEFAULT 0      -- V2; optimistic locking
);

-- Search compares lower-case values, so the index is on the lower-case values.
-- A plain index on (city, state, country) is not used by lower(city) = ?.
CREATE INDEX idx_airport_city_state_country
    ON airport (lower(city), lower(state), lower(country));
```

The reset steps for a local database are in `airline-management-service/HELP.md`, section "SQL".

**Column types to watch:**

- `airport.id` is `CHAR(4)`. Map it with `@JdbcTypeCode(SqlTypes.CHAR)` and `columnDefinition = "char(4)"`.
- `is_operational` is `BOOLEAN NOT NULL`. Map it as `boolean`, not `Boolean`.
- `version` is `BIGINT NOT NULL`. Map it as `long` with `@Version`.

**Test database:** tests never use the Compose `flightdb`, which is shared with `ams-api` and manual testing.
Instead, Testcontainers starts a fresh Postgres in Docker when the tests start and removes it when they end. Testcontainers is a test library that runs Docker containers from Java.
Flyway builds the schema in it (V1, V2), just as in production. No database has to be created by hand, and the Compose Postgres does not have to be running.

The test agent adds this (test-only, no production code):

- Test-scope dependencies in `pom.xml`: `org.springframework.boot:spring-boot-testcontainers` and the Testcontainers Postgres module (`org.testcontainers:testcontainers-postgresql` in Testcontainers 2.x). Let Spring Boot's dependency management pick the versions; don't hard-code them.
- `src/test/java/com/nr/ams/TestcontainersConfiguration.java`:

```java
@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

    /** Same image as the Compose Postgres, so tests run on the same Postgres version and extensions. */
    @Bean
    @ServiceConnection
    PostgreSQLContainer postgres() {
        return new PostgreSQLContainer(DockerImageName.parse("pgvector/pgvector:pg18")
                .asCompatibleSubstituteFor("postgres"));
    }
}
```

- Every test that needs the database (`@SpringBootTest`, `@DataJpaTest`, including `AirlineManagementServiceApplicationTests`) has `@Import(TestcontainersConfiguration.class)`. `@WebMvcTest` and `ApplicationContextRunner` tests don't need it.

Notes:

- `@ServiceConnection` points the datasource at the container and takes priority over `spring.datasource.*`, including an exported `SPRING_DATASOURCE_URL`. So the tests can't hit `flightdb` by accident.
- Spring caches one context per distinct test setup. Each distinct context (for example the one with `bulk-max-size=2`) starts its own container. That is expected; it costs a few seconds each.
- Don't turn on container reuse (`withReuse(true)`). It keeps the container, and its rows, between runs.
- Docker must be running for `./mvnw test`. This machine has Docker 29, which refuses old Testcontainers clients ("client version ... is too old"). Testcontainers 2.0.2 or later works; Spring Boot 4.2.0 manages 2.0.5 (checked on 2026-12-13), so the default is fine.
- The `ams-api` image build runs `./mvnw package -DskipTests`, so it does not need Docker inside Docker.

**Test data:** inserted by the tests, not by a seed migration.
Each test starts from these rows and leaves the table as it found it. One container is shared by all test classes that use the same Spring context, so leftovers from one class could break the next.
Tests delete only the ICAOs they use (the rows below plus the ICAOs the ACs add, such as `VABB`, `VOMM`, `VIDP`, `KLAS`), before and after each test.
Tests never count or clear the whole table; a "nothing saved" check looks up the ICAOs from the request.
The integration tests are **not** `@Transactional`: a rolled-back test transaction would hide whether the service really saved or rolled back, and AC-26 needs real commits.

| `id` | `name` | `city` | `state` | `country` | `is_operational` |
|---|---|---|---|---|---|
| `VOBL` | Kempegowda International Airport | Bengaluru | Karnataka | India | `true` |
| `EGLL` | Heathrow Airport | London | England | United Kingdom | `true` |
| `EGLC` | London City Airport | London | England | United Kingdom | `true` |
| `CYXU` | London International Airport | London | Ontario | Canada | `true` |
| `LTFM` | İstanbul Airport | İstanbul | `NULL` | Türkiye | `true` |

Two cities named London, in two countries, are there on purpose. They test narrowing (AC-3, AC-4) and sort order (AC-1).
`LTFM` tests the case rule for non-ASCII letters (AC-20).

## 6. Business rules

- BR-1: City, state and country are matched as whole values with no regard to case. `london` matches `London`. `Lon` does not match `London`. Both sides of the comparison are lower-cased by Postgres (`lower(a.city) = lower(:city)`), never one side in Java and the other in Postgres (AC-20).
- BR-2: Search inputs are trimmed, and each run of white space is collapsed to one normal space. "White space" means any Unicode white space character: space, tab, new line and the non-breaking space U+00A0 (in Java, the regex `(?U)\s`; note that `String.trim()` and `\s` without `(?U)` miss U+00A0). A blank `state` or `country` is treated as not given. A missing or blank `city` returns `[]` without calling the database.
- BR-3: If `state` is given, an airport whose stored `state` is `NULL` does not match. If `state` is not given, airports match whatever their state is. The same applies to `country`.
- BR-4: Search returns only airports with `is_operational = true`.
- BR-5: Search results are sorted by country, then state, then city, then airport name, all ascending and ignoring case. Airports with no state come last within their country. ICAO is the final tie-break, so the order is always the same.
- BR-6: Only the comparison uses lower case. Stored values are returned as stored.
- BR-7: An ICAO from a path or a body is handled in this order:
  1. Trim white space from both ends (white space as in BR-2, so U+00A0 is trimmed).
  2. The trimmed value must be exactly 4 ASCII letters, `^[A-Za-z]{4}$`. Check this **before** upper-casing, because Java upper-cases `ß` to `SS` and `ı` to `I` (AC-23).
  3. Upper-case it.

  Stored ICAOs are therefore always upper case, so comparing upper-cased ICAOs is the same as comparing them with `lower()`. Look them up by `id` so the primary key index is used; `lower(id) = ?` would skip it.
- BR-8: `POST /admin/airports` is all-or-nothing: one transaction for the whole list. It allows at most `ams.airport.bulk-max-size` items (default 100). If any item is invalid or `null`, or the list is too long, it returns `400`. If any ICAO exists already or appears twice in the list, it returns `409` and names every such ICAO, once each, sorted A to Z, joined by `, `.
- BR-9: Airports added by `POST` are operational (`is_operational = true`), with `version = 0`.
- BR-10: `PUT /admin/airports/{icao}` never changes `is_operational`. It works on switched-off airports too, so an admin can fix their details.
- BR-11: `DELETE` and `PUT .../operational` are idempotent. Calling them again **with the current ETag** gives the same status and leaves the flag as it is. Calling again with the ETag from before the first call gives `412`, because the first call changed the airport.
- BR-12: Before saving, `POST` and `PUT /admin/airports/{icao}` normalise `airportName`, `city`, `state` and `country`:
  1. Trim the value (white space as in BR-2).
  2. Collapse each run of white space to one normal space.
  3. Upper-case the first character of each word. A word is the text between spaces. If the first character is not a letter (for example `(`), the word is left as it is.
  4. Leave every other character as typed.

  For example, `"  new    delhi "` becomes `"New Delhi"`, `"UNITED kingdom"` becomes `"UNITED Kingdom"`, and `"mcCarran"` becomes `"McCarran"`.
- BR-13: Optimistic locking. It catches two kinds of clash:
  - **Across requests** (AC-30): admin A loaded the airport, admin B saved it, then A saves. A's `If-Match` holds an old ETag.
  - **Inside one moment** (AC-26): two requests with the same correct ETag pass the ETag check together.

  **The ETag.** `ETag = "` + Base64url, no padding, of HMAC-SHA256(key = `ams.airport.etag-secret`, message = `<ICAO>:<version>`) + `"`.
  HMAC is a keyed hash: without the secret, nobody can work out the version from the token, or make a valid token. A plain hash of `EGLC:1` could be guessed in a few tries.
  The ICAO is in the message, so one airport's ETag never matches another airport.

  **Steps.** `PUT /admin/airports/{icao}`, `PUT .../operational` and `DELETE` each do this in one transaction:
  1. Check the path ICAO (BR-7), else `400`.
  2. If `If-Match` is missing or blank, return `428` (`If-Match header is required`). Blank means empty or only white space as in BR-2 (so U+00A0 counts), the same check as `TextNormalizer.trim(...)`.
  3. Database call 1: read the row by `id`, which also reads its `version`. If there is no row, return `404`.
  4. Build the ETag from the ICAO and that version. If the `If-Match` value (trimmed) is not exactly equal to it, return `412` and save nothing. Compare in constant time (`MessageDigest.isEqual`). `*`, a list of ETags, a weak ETag (`W/"..."`) or a token without quotes never match.
  5. Database call 2: write only the changed columns, plus `version = version + 1`, with `WHERE id = ? AND version = <version read in step 3>`. If no row changes, someone else changed the airport in between: return `412` with the same `detail`, and save nothing.
  6. Return the ETag for the version after the write.

  If the change would not alter any value (same details, or the flag is already as asked), step 5 writes nothing, the version stays, and step 6 returns the same ETag. Steps 2 and 4 still run, so a stale ETag gives `412` even then.
  The version is internal. It is never in a response body, and a `version` sent by a client is ignored (AC-24).
  Both clash kinds return the same `412` and `detail`, so a client has one rule: reload the airport and try again.

## 7. Design notes

**Before you start:**

- Docker must be running. The tests start their own Postgres with Testcontainers (section 5).
- The Maven wrapper (`.mvn/wrapper/maven-wrapper.properties`) is present locally. Don't change it.
- Don't edit V1. The schema change is the new V2 (section 5).
- The first version of this spec is already implemented and its 58 tests pass. This round changes that code and those tests; it does not start again.

| Layer | Class | Responsibility |
|---|---|---|
| Controller | `com.nr.ams.controller.AirportController` | `GET /airports`. No logic beyond mapping. |
| Controller | `com.nr.ams.controller.AirportAdminController` | The five `/admin/airports` endpoints. Validates the request body (`@RequestBody @NotEmpty List<@NotNull @Valid AirportCreateRequest>`; without `@NotNull`, Bean Validation skips `null` items). Reads `If-Match` with `@RequestHeader(name = HttpHeaders.IF_MATCH, required = false)`, passes it to the service, and sets the `ETag` header from the result (`ResponseEntity...eTag(...)`). No logic beyond mapping. |
| Controller advice | `com.nr.ams.controller.ApiExceptionHandler` | `@RestControllerAdvice` that turns `AirportNotFoundException` into `404`, `DuplicateAirportException` into `409`, `IfMatchRequiredException` into `428`, `AirportChangedException` into `412`, and `BatchTooLargeException` / `InvalidIcaoException` into `400`, as `ProblemDetail`. |
| Service | `com.nr.ams.service.AirportInfoService` | Prepares search inputs (BR-2). Normalises and checks the path ICAO (BR-7); request bodies arrive already normalised (see below). Owns the transactions. Checks the batch limit and duplicates before saving (BR-8). Runs the BR-13 steps: `If-Match` present, ETag equal, flush inside the method. Converts entities to DTOs inside the transaction, because OSIV is off. Methods: `search`, `addAll`, `AirportResult get(String icao)`, `AirportResult update(String icao, String ifMatch, AirportUpdateRequest request)`, `String setOperational(String icao, boolean operational, String ifMatch)` (returns the new ETag). |
| Helper | `com.nr.ams.service.AirportEtags` | Spring bean holding the secret. `String of(String icao, long version)` builds the quoted ETag; `boolean matches(String ifMatch, String icao, long version)` compares in constant time (BR-13). |
| Helper | `com.nr.ams.service.TextNormalizer` | Pure static functions for BR-2, BR-7 and BR-12, used by the service and by the request records. Easy to unit test. |
| Config | `com.nr.ams.config.AirportProperties` | `@ConfigurationProperties("ams.airport")` and `@Validated` record with `@Positive int bulkMaxSize` and `@NotBlank String etagSecret` (AC-27). |
| Repository | `com.nr.ams.repository.AirportInfoRepository` | `JpaRepository<Airport, String>`. One `@Query` for the search, with the filter and sort from BR-1 to BR-5. |
| Entity | `com.nr.ams.entity.Airport` | Maps `airport`. Keeps `Persistable<String>`. Adds `@Version long version` and `@DynamicUpdate`. See "Column types to watch" in section 5. |
| DTOs | `com.nr.ams.dto.AirportResponse`, `AirportCreateRequest`, `AirportUpdateRequest`, `AirportResult(AirportResponse airport, String etag)` | Java records with Bean Validation annotations on the request records. No `version` field in any of them. `AirportResult` never goes to JSON as a whole; the controller puts `airport` in the body and `etag` in the header. |
| Exceptions | `com.nr.ams.service.AirportNotFoundException`, `DuplicateAirportException`, `BatchTooLargeException`, `InvalidIcaoException`, `IfMatchRequiredException`, `AirportChangedException` | Thrown by the service. |

**Normalise inside the request records, not in the service.**
The section 4 rules apply after normalising, but `@Valid` runs in the controller, before the service.
For example, `@Pattern("^[A-Z]{4}$")` would reject `" vidp "` in AC-12 before the service could upper-case it.
So `AirportCreateRequest` and `AirportUpdateRequest` normalise their own fields in the record's compact constructor, by calling `TextNormalizer` (BR-7, BR-12).
Jackson calls that constructor while it reads the body, so validation then checks the normalised values.
For the ICAO, `TextNormalizer.icao` trims, and upper-cases only if the trimmed value is 4 ASCII letters; otherwise it returns the trimmed value unchanged, so `@Pattern` rejects it (`aßb` stays `aßb`, not `ASSB`).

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
Catch `DataIntegrityViolationException` from the batch save, and return the same `409` as BR-8, naming every ICAO in the batch (the transaction is aborted, so the exact clashing ICAO cannot be looked up).
Do this only when the cause is a unique violation (Postgres SQLState `23505`). Any other integrity error is a bug, not a duplicate; let it through as a `500`.

**Optimistic locking (BR-13).**
`@Version` makes Hibernate add `AND version = ?` to every `UPDATE` and raise an error when no row changes.
`@DynamicUpdate` makes the `UPDATE` list only the changed columns, so a `DELETE` writes only `is_operational` and `version`.
Hibernate does not run an `UPDATE` when no field changed, so a call that changes nothing keeps the version (AC-25).
Flush inside the service method, so the clash happens there and not at commit time, outside the method.
After the flush, Hibernate has already raised the entity's `version`, so the new ETag can be built from it:

```java
@Transactional
public AirportResult update(String icao, String ifMatch, AirportUpdateRequest request) {
    Airport airport = loadForChange(icao, ifMatch);                // BR-13 steps 1-4 (call 1: SELECT by id)
    airport.updateDetails(request.airportName(), request.city(), request.state(), request.country());
    flush(airport.getId());                                        // call 2: UPDATE ... WHERE id = ? AND version = ?
    return new AirportResult(AirportResponse.from(airport), etags.of(airport.getId(), airport.getVersion()));
}

private Airport loadForChange(String rawIcao, String ifMatch) {
    String icao = checkIcao(rawIcao);                              // 400
    if (ifMatch == null || TextNormalizer.trim(ifMatch).isEmpty()) {   // not isBlank(): it misses U+00A0
        throw new IfMatchRequiredException();                      // 428
    }
    Airport airport = repository.findById(icao).orElseThrow(() -> new AirportNotFoundException(icao)); // 404
    if (!etags.matches(ifMatch, icao, airport.getVersion())) {
        throw new AirportChangedException(icao);                   // 412
    }
    return airport;
}

private void flush(String icao) {
    try {
        repository.flush();
    } catch (OptimisticLockingFailureException e) {
        throw new AirportChangedException(icao);                   // 412, same detail
    }
}
```

`setOperational` does the same.
The repository proxy turns Hibernate's error into Spring's `ObjectOptimisticLockingFailureException`, a subclass of `OptimisticLockingFailureException`.

**Why `If-Match` is read with `required = false`.**
With `required = true`, Spring answers a missing header with its own `400`. The spec wants `428`, so the service checks it.
Don't use Spring's `WebRequest.checkNotModified(...)` either: it returns a `412` with no `ProblemDetail` body, and treats `*` as a match.

**Why the batch limit is checked in the service:** `@Size(max = ...)` needs a constant, so it cannot read the config value. The service checks the size and throws `BatchTooLargeException`.

**Search query sketch** (JPQL; the service passes trimmed and collapsed values, **not** lower-cased, or `null` for a missing state or country):

```sql
SELECT a FROM Airport a
WHERE a.operational = true
  AND lower(a.city) = lower(CAST(:city AS string))
  AND (:state IS NULL OR lower(a.state) = lower(CAST(:state AS string)))
  AND (:country IS NULL OR lower(a.country) = lower(CAST(:country AS string)))
ORDER BY lower(a.country), lower(a.state) NULLS LAST, lower(a.city), lower(a.name), a.id
```

The left side is still `lower(city)`, so the index in section 5 is still used.
The `CAST(... AS string)` is needed: without it, a `null` state or country reaches Postgres untyped, and `lower(:state)` fails with `function lower(bytea) does not exist`. In a native query, use `CAST(:state AS text)`.

**Config or dependency changes:**

- `spring-boot-starter-validation` is already in `pom.xml`.
- `application.yaml` already has `bulk-max-size`. Add `etag-secret`:

```yaml
ams:
  airport:
    bulk-max-size: ${AMS_AIRPORT_BULK_MAX_SIZE:100}   # max airports in one POST /admin/airports
    etag-secret: ${AMS_AIRPORT_ETAG_SECRET:local-dev-etag-secret}   # HMAC key for admin ETags; set a real secret outside laptops
```

- Changing the secret makes every ETag already handed out stale (`412`). Admins just reload.

- New test-scope dependencies and `TestcontainersConfiguration` (section 5), added by the test agent.

## 8. Test plan

| AC / BR | Test class | Test method | Type |
|---|---|---|---|
| AC-1, BR-5 | `AirportControllerIntegrationTest` | `searchByCity_returnsAllAirportsSorted` | `@SpringBootTest` + MockMvc + Postgres |
| AC-2 | `AirportControllerIntegrationTest` | `searchByCity_singleAirport` | `@SpringBootTest` + MockMvc + Postgres |
| AC-3 | `AirportControllerIntegrationTest` | `searchByCityAndState_narrowsResult` | `@SpringBootTest` + MockMvc + Postgres |
| AC-4 | `AirportControllerIntegrationTest` | `searchByCityStateCountry_narrowsResult` | `@SpringBootTest` + MockMvc + Postgres |
| AC-5, BR-1, BR-2, BR-6 | `AirportControllerIntegrationTest` | `search_ignoresCaseAndExtraSpaces_returnsStoredValues` | `@SpringBootTest` + MockMvc + Postgres |
| AC-6, BR-2, BR-3 | `AirportControllerIntegrationTest` | `search_noMatch_returnsEmptyList` (parameterised over the AC-6 table) | `@SpringBootTest` + MockMvc + Postgres |
| AC-20, BR-1 | `AirportControllerIntegrationTest` | `search_nonAsciiCity_matchesLikeTheDatabase` | `@SpringBootTest` + MockMvc + Postgres |
| AC-7 | `AirportAdminControllerIntegrationTest` | `delete_setsNotOperational_keepsRow` | `@SpringBootTest` + MockMvc + Postgres |
| AC-8, BR-4 | `AirportAdminControllerIntegrationTest` | `deletedAirport_isNotReturnedBySearch` | `@SpringBootTest` + MockMvc + Postgres |
| AC-9 | `AirportAdminControllerIntegrationTest` | `setOperational_makesAirportSearchable` | `@SpringBootTest` + MockMvc + Postgres |
| AC-10, BR-11 | `AirportAdminControllerIntegrationTest` | `deleteAndSetOperational_areIdempotent` | `@SpringBootTest` + MockMvc + Postgres |
| AC-21, BR-7 | `AirportAdminControllerIntegrationTest` | `adminCalls_lowerCasePathIcao_work` | `@SpringBootTest` + MockMvc + Postgres |
| AC-11, BR-9 | `AirportAdminControllerIntegrationTest` | `bulkAdd_savesAllAsOperational` | `@SpringBootTest` + MockMvc + Postgres |
| AC-12, BR-7, BR-12 | `AirportAdminControllerIntegrationTest` | `bulkAdd_normalisesTextAndIcao` | `@SpringBootTest` + MockMvc + Postgres |
| AC-13, BR-8 | `AirportAdminControllerIntegrationTest` | `bulkAdd_existingOrRepeatedIcao_returns409_savesNothing` | `@SpringBootTest` + MockMvc + Postgres |
| AC-14, BR-8 | `AirportAdminControllerIntegrationTest` | `bulkAdd_invalidItem_returns400_savesNothing` (parameterised over the AC-14 table) | `@SpringBootTest` + MockMvc + Postgres |
| AC-15, BR-8 | `AirportAdminBatchLimitIntegrationTest` | `bulkAdd_overConfiguredLimit_returns400` | `@SpringBootTest(properties = "ams.airport.bulk-max-size=2")` + MockMvc + Postgres |
| AC-27 | `AirportPropertiesTest` (package `com.nr.ams.config`) | `bulkMaxSize_zeroOrNegative_failsStartup`, `etagSecret_blank_failsStartup` | Unit, `ApplicationContextRunner` with the properties class and validation; no database |
| AC-16, BR-10, BR-12 | `AirportAdminControllerIntegrationTest` | `update_normalisesDetails_keepsOperationalFlag` | `@SpringBootTest` + MockMvc + Postgres |
| AC-17 | `AirportAdminControllerIntegrationTest` | `update_invalidBody_returns400` | `@SpringBootTest` + MockMvc + Postgres |
| AC-22 | `AirportAdminControllerIntegrationTest` | `update_withoutState_clearsState` | `@SpringBootTest` + MockMvc + Postgres |
| AC-18 | `AirportAdminControllerIntegrationTest` | `adminCalls_unknownIcao_return404` | `@SpringBootTest` + MockMvc + Postgres |
| AC-19, BR-7 | `AirportAdminControllerIntegrationTest` | `adminCalls_malformedIcao_return400` | `@SpringBootTest` + MockMvc + Postgres |
| AC-23, BR-7 | `AirportAdminControllerIntegrationTest` | `icao_nonAsciiOrInnerSpace_returns400_nbspAroundIsTrimmed` | `@SpringBootTest` + MockMvc + Postgres |
| AC-24, BR-13 | `AirportAdminControllerIntegrationTest` | `version_isNeverSentOrRead` | `@SpringBootTest` + MockMvc + Postgres |
| AC-25, BR-13 | `AirportAdminControllerIntegrationTest` | `version_bumpsOnRealChangeOnly` | `@SpringBootTest` + MockMvc + Postgres |
| AC-28, BR-13 | `AirportAdminControllerIntegrationTest` | `getOne_returnsAirportAndEtag` | `@SpringBootTest` + MockMvc + Postgres |
| AC-29, BR-13 | `AirportAdminControllerIntegrationTest` | `adminChange_withoutIfMatch_returns428` (one case per admin change, missing and blank) | `@SpringBootTest` + MockMvc + Postgres |
| AC-30, BR-13 | `AirportAdminControllerIntegrationTest` | `adminChange_staleOrWrongEtag_returns412_changesNothing` | `@SpringBootTest` + MockMvc + Postgres |
| AC-31, BR-13 | `AirportAdminControllerIntegrationTest` | `adminChange_returnsNewEtag` | `@SpringBootTest` + MockMvc + Postgres |
| (all database tests) | `TestcontainersConfiguration` (package `com.nr.ams`) | shared `@TestConfiguration`, not a test itself | Test setup |
| AC-24, BR-13 | `AirportEtagsTest` | same input gives the same token; other version, other ICAO or other secret gives another token; token is quoted; `matches` refuses `*`, `W/"..."`, a list and an unquoted token | Unit |
| AC-26, BR-13 | `AirportInfoServiceConcurrencyIntegrationTest` (package `com.nr.ams.service`) | `update_rowChangedMeanwhile_throwsAirportChanged`, `switchOff_rowChangedMeanwhile_throwsAirportChanged`, `switchOn_rowChangedMeanwhile_throwsAirportChanged` | `@SpringBootTest` + Postgres, no MockMvc (see below) |
| AC-26 (HTTP part), AC-29 | `AirportAdminControllerTest` | `airportChanged_returns412ProblemDetail`, `ifMatchRequired_returns428ProblemDetail` (one case per admin change); the `If-Match` header reaches the service unchanged; the result's ETag is set as the `ETag` header | `@WebMvcTest(AirportAdminController.class)` with `@MockitoBean AirportInfoService` |
| BR-1, BR-3, BR-4, BR-5 | `AirportInfoRepositoryTest` | one test per rule; for BR-5, names that differ in case (for example `beta Airport` and `Charlie Airport`, saved directly so they skip normalising) come out in case-insensitive order | `@DataJpaTest` + `@AutoConfigureTestDatabase(replace = NONE)` + Postgres |
| BR-2, BR-7, BR-12 | `TextNormalizerTest` | trim, collapse white space including U+00A0 and tab, capitalise the first letter of each word, keep other letters as typed, word starting with a non-letter, blank and `null` input, ICAO rules from BR-7 (`aßb`, `ıstn` unchanged; NBSP around trimmed) | Unit |
| BR-2, BR-7, BR-8 | `AirportInfoServiceTest` | blank city skips the repository, search passes trimmed and collapsed values (not lower-cased), ICAO handling, batch limit, duplicate detection with sorted names, only SQLState `23505` becomes `409` | Unit (Mockito) |

All test classes live in the same package as the class under test (for example `src/test/java/com/nr/ams/controller/AirportAdminControllerIntegrationTest.java`).
`AirportAdminBatchLimitIntegrationTest` is its own class because a different property value starts a separate Spring context.

**How to write the AC-26 test.**
The service must read the row, then someone else must commit a change, then the service must write.
One way, with `TransactionTemplate` and a `JdbcTemplate`:

1. Start an outer transaction. In it, call `repository.findById("EGLC")`. The entity, with `version = 0`, is now in the persistence context.
2. Still inside, run a second `TransactionTemplate` with `PROPAGATION_REQUIRES_NEW` (its own connection) that runs `UPDATE airport SET name = 'Changed Elsewhere', version = version + 1 WHERE id = 'EGLC'` and commits.
3. Still inside the outer transaction, call the service method with `If-Match` = `etags.of("EGLC", 0)`. It joins the outer transaction, and its `findById` returns the cached entity with the old version. So the ETag check passes, and the flush finds no row with `version = 0`.
4. Assert `AirportChangedException` with the exact message, then assert the row has the step 2 values (`name = 'Changed Elsewhere'`, `version = 1`, and the flag unchanged).

The HTTP mapping is tested separately in `AirportAdminControllerTest`, with the service mocked to throw `AirportChangedException("EGLC")`.

**ETags in the integration tests.**
Get the current ETag with `GET /admin/airports/{icao}` and read the response's `ETag` header. Don't build it in the test from the version, except in AC-26 and `AirportEtagsTest`.
Add a small helper in the test class, for example `String etagOf(String icao)`.
Boot 4.2 packages: `org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest`, `org.springframework.test.context.bean.override.mockito.MockitoBean`.

**MockMvc and encoded query strings.**
`get("/airports?city=%20%20")` encodes the `%` again, so the server receives the text `%20%20`, not two spaces.
For values with spaces, NBSP or non-ASCII letters (AC-5, AC-6, AC-20), use `get("/airports").param("city", "  ")`.
For a path ICAO with NBSP or non-ASCII letters (AC-23), use the URI-template form, for example `delete("/admin/airports/{icao}", " vobl ")`.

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

**Resolved on 2026-12-13**

- Q10. Clients never see the version; the service reads the row, then writes with the version check (BR-13, AC-24).
- Q11. `DELETE` is version-checked too, so no future change can assume what it leaves alone (BR-13, AC-26).
- Q12. `PUT /admin/airports/{icao}` is version-checked with the version read from the database, and writes only the changed columns (`@DynamicUpdate`).
- Q13. The version column is a new `V2`. At release 1.0.0 all migrations are merged into V1 (`CLAUDE.md`).
- Q14. ICAOs must be ASCII letters A to Z (BR-7, AC-23), and the smaller review fixes are accepted.
- Q15. The version must also catch the form scenario (admin A loads, admin B saves, A saves). The client holds an opaque `ETag` and sends it back in `If-Match`, which is required on all three admin changes (BR-13, AC-28 to AC-31).

## 10. Definition of done

- [x] Every AC and BR has a passing test listed in section 8, written by the test agent.
- [x] `./mvnw test` passes with JDK 25, and the real output is pasted in the hand-back.
- [x] `V2__airport_version.sql` adds the `version` column from section 5. V1 is unchanged.
- [x] Tests that need a database run against the Testcontainers Postgres, and `flightdb` has no rows added or removed by the tests.
- [x] Errors are ProblemDetail and match section 4.
- [x] `ams.airport.bulk-max-size` reads from `AMS_AIRPORT_BULK_MAX_SIZE` with a default of 100, and must be positive.
- [x] `ams.airport.etag-secret` reads from `AMS_AIRPORT_ETAG_SECRET` with a laptop default, and must not be blank.
- [x] The review agent's findings are resolved or accepted by the user.
- [x] The spec is updated if the code had to differ from it, and Status is set to Done by the main session.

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
| 2026-12-13 | Reopened (In-Review) after the independent code review and the user's decisions (Q10–Q14). Added optimistic locking: internal `version` column in new `V2__airport_version.sql`, `@Version` + `@DynamicUpdate`, read-then-write with a version check on PUT, switch-on and DELETE, `409` `AirportChangedException` (BR-13, AC-24 to AC-26). Search lower-cases both sides in Postgres (BR-1, AC-20, new test row `LTFM`). ICAO must be ASCII A to Z, checked before upper-casing (BR-7, AC-23). White space includes NBSP (BR-2, BR-12). `null` list items give `400` (AC-14). Only SQLState `23505` counts as a duplicate. Duplicate names sorted, exact `detail` texts asserted (AC-13, AC-14). `bulk-max-size` must be positive (AC-27). Added AC-21 (lower-case path ICAO) and AC-22 (PUT without state). Full-body and column checks for AC-11, AC-12, AC-16. Tests move to a separate `flightdb_test` database, only touch their own ICAOs, and are not `@Transactional`. Lost updates across requests are recorded as out of scope. |
| 2026-12-13 | Q15: lost updates across requests are now in scope. New `GET /admin/airports/{icao}` returns an `ETag` (HMAC of ICAO and version, secret `ams.airport.etag-secret`). `If-Match` is required on `PUT`, `PUT .../operational` and `DELETE`: missing gives `428`, stale or wrong gives `412`. The read-to-write clash (AC-26) now also gives `412`, with the detail `... Reload it and try again.`, instead of `409`. Successful changes return the new `ETag`. Added AC-28 to AC-31; updated AC-10, AC-18, AC-24, AC-26, AC-27, BR-11, BR-13, section 4, design notes and test plan. |
| 2026-12-13 | Test database: replaced the hand-made `flightdb_test` with a throw-away Postgres from Testcontainers (`pgvector/pgvector:pg18`, `@ServiceConnection`), set up by the test agent. Dropped `src/test/resources/config/application.yaml` and `TEST_DATASOURCE_URL`. Tests still clean up their own rows. |
| 2026-12-13 | Code notes from the code agent: the search casts each parameter (`lower(CAST(:city AS string))`), because a `null` parameter made Postgres fail with `lower(bytea)`; every `ProblemDetail`, including Spring's own `400`s, carries `instance`. |
| 2026-12-13 | Code review (round 2) findings decided by the user: Spring's automatic `304` on the admin GET is accepted and noted in Out of scope; a real ETag secret for Compose is deferred to the security spec. Test fixes sent to a test agent: `NBSP` constants were plain spaces in `TextNormalizerTest` and `AirportInfoServiceTest`; a meaningless "no `7` in the token" assertion is removed. Other findings accepted as is. |
| 2026-12-13 | Re-review of the test fixes: BR-13 step 2 now says "blank" uses the BR-2 white space (U+00A0 counts), matching the code; the design-note sketch no longer uses `isBlank()`. `of_doesNotShowTheVersion` is deleted (other `AirportEtagsTest` tests cover AC-24). |
| 2026-12-13 | Last re-review: `AirportInfoServiceTest` and `AirportAdminControllerIntegrationTest` now send malformed ICAOs with white space around them (space, tab, U+00A0) and expect fixed `detail` texts from AC-23, so the "after trimming" rule is really tested. Final run: 128 tests, 0 failures, 0 errors, 0 skipped (JDK 25, Testcontainers). All review findings are fixed or accepted by the user. Status Done. |
