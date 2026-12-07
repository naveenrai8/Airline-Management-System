# HELP

## SQL

The service uses the Compose Postgres database `flightdb`.
User is `learner`, password is `learner_pass`, and the host port is `55432`.

### Log in

From the repo root (`/Users/naveen.rai/Office/repos/ams`), open `psql` inside the Postgres container.
This needs no local `psql` and no password:

```bash
docker compose exec postgres psql -U learner -d flightdb
```

Or connect from the Mac with a local `psql`, through the published port:

```bash
PGPASSWORD=learner_pass psql -h localhost -p 55432 -U learner -d flightdb
```

Run one command without opening the prompt (add `-T` when there is no terminal, for example in a script):

```bash
docker compose exec -T postgres psql -U learner -d flightdb -c "SELECT * FROM airport;"
```

Leave the prompt with `\q`.

### Look around

```sql
\dt                     -- list tables
\d airport              -- columns and indexes of one table
\di                     -- list indexes
SELECT version, description, installed_on FROM flyway_schema_history;  -- migrations Flyway has run
```

### Reset the local database

This deletes every table in `flightdb`, including `flyway_schema_history`.
Use it only on the local database, when a migration that was already applied has been edited (for example, SPEC-001 changed V1):

```sql
DROP SCHEMA public CASCADE;
CREATE SCHEMA public;
```

Deleting only the row in `flyway_schema_history` is not enough.
The old tables would still exist, so V1 would fail with `relation "airport" already exists`.

Flyway runs all migrations again the next time the app or the tests start.
Check the result afterwards:

```sql
\d airport
SELECT version, description FROM flyway_schema_history;
```
