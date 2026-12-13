# SPEC-<NNN>: <Short title>

<!--
How to use this template:
1. Copy it to docs/<project>/specs/<NNN>-<kebab-title>.md (e.g. docs/airline-management-service/specs/001-airport-by-short-name.md).
2. Fill every section. Write "None" instead of deleting a section, so a reader knows it was considered.
3. Status flow: Draft -> In-Review -> Ready -> In progress -> Done.
   In-Review means the spec is written and waiting for a review (the user may ask Claude to review it).
   Move Status to Ready only when the review is done and "Open questions" is empty. The code agent only picks up Ready specs.
4. Delete these HTML comments once the section is filled.
-->

| Field | Value |
|---|---|
| Status | Draft / In-Review / Ready / In progress / Done |
| Project | `<project-folder>` |
| Scenario | `scenarios.md` → `## <Title>` |
| Depends on | SPEC-<NNN>, or None |
| Last updated | <YYYY-MM-DD> |

## 1. Goal

<!-- One or two sentences. What can a user do after this ships that they could not do before, and why it matters. -->

<goal>

## 2. Scope

**In scope**

- <thing this spec delivers>

**Out of scope**

<!-- Name the things a reader might assume are included but are not. This stops the agent from building extra. -->

- <thing this spec does not deliver, and which spec will, if known>

## 3. Acceptance criteria

<!--
Each criterion is one observable behaviour, written as Given / When / Then.
Number them AC-1, AC-2, ... Every AC must map to at least one test in section 8.
Cover the happy path, each validation error, and "not found".
Use real example values, not placeholders, so the test can copy them.
-->

**AC-1: <happy path name>**
- Given <starting data>
- When <request>
- Then <status code and response body>

**AC-2: <not found / invalid input name>**
- Given <starting data>
- When <request>
- Then <status code and ProblemDetail>

## 4. API contract

### Request

`<METHOD> <path>`

| Name | In | Type | Required | Rules | Example |
|---|---|---|---|---|---|
| `<name>` | path / query / body | `<type>` | Yes / No | <format, length, case> | `<value>` |

<!-- Request body, if any. Delete the block if there is none. -->

```json
{
}
```

### Success response

`<status code>`

```json
{
}
```

| Field | Type | Source column | Notes |
|---|---|---|---|
| `<field>` | `<type>` | `<table>.<column>` | <null rules, format> |

### Error responses

<!-- All errors are RFC 7807 ProblemDetail (spring.mvc.problemdetails.enabled). List every error the endpoint can return. -->

| When | Status | `title` | `detail` example |
|---|---|---|---|
| <condition> | `<code>` | `<title>` | `<detail>` |

```json
{
  "type": "about:blank",
  "title": "<title>",
  "status": <code>,
  "detail": "<detail>",
  "instance": "<path>"
}
```

## 5. Data

<!--
Flyway owns the schema. Any schema or seed change is a new V<n>__<desc>.sql. Never edit an applied migration.
Call out CHAR / INTERVAL / NUMERIC columns, because the entity mapping needs care (@JdbcTypeCode(SqlTypes.CHAR), Duration, BigDecimal).
-->

**Tables read:** `<table>` (<columns used>)

**Tables written:** `<table>`, or None

**New migration:** `V<n>__<desc>.sql`, or None

```sql
-- schema change or seed rows, if any
```

**Test data:** <rows each test needs, and whether they come from a seed migration or are inserted by the test>

## 6. Business rules

<!-- Rules that are not obvious from the API table: case handling, trimming, sorting, time zones, rounding, what "between" means. Number them so code review can point at them. -->

- BR-1: <rule>

## 7. Design notes

<!-- Enough for the agent to land the code in the right place. Not a full design. Layering is controller -> service -> repository under com.nr.ams. OSIV is off, so load everything the response needs inside the service. -->

| Layer | Class | Responsibility |
|---|---|---|
| Controller | `com.nr.ams.controller.<Name>Controller` | <mapping, validation> |
| Service | `com.nr.ams.service.<Name>Service` | <logic, transaction boundary> |
| Repository | `com.nr.ams.repository.<Name>Repository` | <query> |
| Entity / DTO | `com.nr.ams.<package>.<Name>` | <mapping notes> |

**Config or dependency changes:** <new pom.xml dependency, new application.yaml key with env-var default>, or None

## 8. Test plan

<!--
Tests live in src/test/java, same package as the class under test.
At least one end-to-end test through the API. Repository/SQL tests run against the Testcontainers Postgres with Flyway, not H2 (see CLAUDE.md, test rules).
-->

| AC / BR | Test class | Test method | Type |
|---|---|---|---|
| AC-1 | `<Name>ControllerIT` | `<method>` | `@SpringBootTest` + Postgres |
| AC-2 | `<Name>ControllerTest` | `<method>` | `@WebMvcTest` |
| BR-1 | `<Name>ServiceTest` | `<method>` | Unit |

## 9. Open questions

<!-- Anything not decided yet. The spec cannot move to Ready while this list has items. Record the answer in the right section, then delete the question. -->

- [ ] <question> (owner: <who decides>)

## 10. Definition of done

- [ ] Every AC and BR has a passing test listed in section 8, written by the test agent.
- [ ] `./mvnw test` passes with JDK 25, and the real output is pasted in the hand-back.
- [ ] Any schema change is a new Flyway migration.
- [ ] Errors are ProblemDetail and match section 4.
- [ ] Any new config reads from an env var with a laptop default.
- [ ] The review agent's findings are resolved or accepted by the user.
- [ ] The spec is updated if the code had to differ from it, and Status is set to Done.

## 11. Changelog

| Date | Change |
|---|---|
| <YYYY-MM-DD> | Created |
