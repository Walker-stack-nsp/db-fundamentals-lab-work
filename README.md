# Bright Path Tutoring Centre: Data Foundation

The database and Java data-access layer for Bright Path Tutoring Centre, built for the Database Fundamentals applied lab. It answers the centre's business questions, makes a tutor double-booking impossible, and keeps the full history of every session, rate and change.

## What is in the repository

| Item | What it holds |
|---|---|
| `conceptual ERD revised (2).png`, `Logical ERD revised (2).png` | The conceptual and logical data models |
| `AMBIGUITY_LOG.md` | Everything the brief left unclear, the decision taken and why |
| `DESIGN_RATIONALE.md` | Modelling and normalisation decisions, how group sessions fit without a rebuild, and where the progress notes belong |
| `src/main/resources/db/schema.sql` | The PostgreSQL schema (DDL) |
| `src/main/resources/db/queries/` | One annotated query per business question, plus the billing statement queries |
| `src/main/resources/seed/` | The centre's export, loaded as seed data |

## Requirements

- JDK 24 (the version set in `pom.xml`)
- Maven 3.9 or later
- PostgreSQL 13 or later. The database user must be allowed to run `CREATE EXTENSION btree_gist`; the database owner can.

## Setup

1. Create an empty database, for example `db_fundamentals`.
2. Copy `.env.example` to `.env` in the project root and fill in your values:

   ```
   DB_URL=jdbc:postgresql://localhost:5432/db_fundamentals
   DB_USER=postgres
   DB_PASSWORD=change-me
   ```

   `DatabaseConfig` reads these three keys. A real environment variable with the same name takes priority over the file. `.env` is ignored by Git, so credentials are never committed.

## Running

| Command | What it does |
|---|---|
| `mvn test` | Runs every test. Tests work in their own schema, `bright_path_test`, which is dropped and recreated before each test, so the data in `public` is never touched |
| `mvn compile exec:java -Dexec.mainClass=BrightPath` | Creates any missing tables, loads the seed data once, writes the progress notes, and prints the answers to the business questions and the billing statements |
| `mvn compile exec:java -Dexec.mainClass=demo.DataAccessDemo` | Runs create, read, update and delete for families and students against the database, and removes its own rows afterwards |

Both programs can also be run from the IDE by running their `main` methods. Run them from the project root, so that `.env` is found and the notes are written to `progress-notes/`.

## Project layout

| Package | Responsibility |
|---|---|
| `db` | Configuration, connections, and the `DatabaseInitializer` that creates missing tables from `schema.sql` |
| `model`, `dao` | The `Family` and `Student` entities and their JDBC data-access classes |
| `seed` | Reading the CSV export and loading it in one transaction |
| `notes` | Writing progress notes as files, one folder per session |
| `reports` | The business questions and billing statements |
| `demo` | The runnable data-access demo |

## Output folders

- `progress-notes/` is created by the seed load, with one folder per session that has a note. Git ignores it because it is generated.
- `target/` is Maven's build output.