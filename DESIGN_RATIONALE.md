# Bright Path Tutoring Centre
## Design Rationale

This explains the main decisions behind the data model and schema, how the schema takes on group sessions without a rebuild, and where the tutors' free-form notes belong. The individual ambiguities and their resolutions are in `AMBIGUITY_LOG.md`.
 
---

### 1. Key modelling decisions

**A session is an identity with a history of versions.** The centre's two hardest problems, disputed bills and reschedules that cannot be reconstructed, both come from overwriting data. So `session` holds only what never changes (its identity and its notes folder), and everything that can change (tutor, subject, time, status, rate) lives in `session_history`, one row per version. A reschedule or status change retires the current version and adds a new one; nothing is overwritten. Any session's full story is therefore a simple ordered read of its versions, with who made each change and when.

**Rates belong to sessions, and a rate is never edited.** The export shows a student's current rate on every row, which is exactly why the centre loses old rates. I made rates a catalogue (`hourly_rate`) whose amounts are final once created; a rate is retired with `is_outdated`, never changed or deleted. Each session version points at the rate it was charged, so a bill from any date can always be explained. Because rates belong to sessions, "a student's rate on a date" is answered from the student's most recent session on or before that date (ambiguity log, item 8).

**Attendance is per student per session.** `attendance_records` links a student to a session and records whether they attended. `is_present` is NULL until known, and stays NULL when the tutor cancels, so a tutor's cancellation never counts against a student.

**Billing is per student per session, and the family is reached through the student.** A student belongs to exactly one family, so storing the family again on each bill would duplicate a fact the student already holds.

**Accountability is recorded by the database.** Every session version records the staff member who created it. Rate creation and changes to `is_outdated` are written to `audit_log` by triggers, and a rate change that names no staff member is refused. This makes "who changed it and when" impossible to skip, rather than something the application has to remember.

**Any tutor can teach any subject.** The tutor data does not restrict subjects consistently (18 of the 41 exported sessions break the listed pairings), so I did not model a tutor-subject restriction. Tutor and subject each relate directly to a session version.
 
---

### 2. Normalisation to third normal form

The export breaks normal form in several ways, and each one maps to a problem the centre reported:

| In the export | Problem | In the schema |
|---|---|---|
| Guardian name, phone and email repeated on every session row | Update anomalies; one guardian appears with two email spellings | `family`, referenced by `student` |
| `subjects` stored as `"Maths; Science"` in one field | Not atomic (breaks first normal form) | `subject` as its own table |
| The rate repeated on every row and overwritten when it changes | Old rates vanish, so past bills cannot be explained | `hourly_rate`, referenced by each session version |
| A reschedule written as a new row, linked only by a time | The same session has several identities | One `session` with several `session_history` versions |

In the resulting tables every non-key column depends on the key, the whole key, and nothing but the key:

- **No transitive dependencies.** Billing does not store the family (it depends on the student, not the bill), and does not store an amount (it depends on the session version's rate and length). Both are derived where they are needed, in the billing statement view.
- **One deliberate duplication, `residential_address` on both `student` and `family`.** This is not a transitive dependency: a student's address is a fact about the student and can differ from the guardian's (ambiguity log, item 2).
- **One controlled redundancy, `is_current`.** It could be derived as "the latest version", but the double-booking rule needs it on the row. A unique index guarantees exactly one current version per session, and a trigger allows it only to change from true to false, so it can never disagree with the history.

---

### 3. Rules made true by design

The centre said a tutor must never be double-booked. That rule, and the others the brief implies, are enforced by PostgreSQL itself, so no application bug or direct data fix can break them:

| Rule | How |
|---|---|
| A tutor is never booked for overlapping times | Exclusion constraint on tutor and time range, over current, non-cancelled versions. It refused the double booking hidden in the export (row 40) |
| A session has one current version, and history is never edited or deleted | Partial unique index and an append-only trigger |
| Rates are final, bills and audit entries are permanent | Triggers that refuse the change |
| A cancellation says why | `CHECK` on `reason` |
| No duplicate families or subjects through letter case | Unique indexes on `lower(...)` |

**Every foreign key uses `ON DELETE RESTRICT`, and none uses `CASCADE`.** Each one protects evidence. A family with students cannot be deleted because bills reach the family through them; a student with attendance cannot be deleted because attendance backs bills and reports; a rate, tutor or subject used by a session cannot be deleted because it explains that session. A cascade would let one delete quietly erase the history the centre needs for disputes (ambiguity log, item 20).
 
---

### 4. Taking on group sessions without a rebuild

Group sessions needed no new tables, because the model never assumed one student per session:

- Students join a session through `attendance_records`, one row each, so a group session is a session with several rows. A unique constraint stops the same student being added twice.
- The double-booking rule applies to the session's tutor and time, not to students, so a tutor teaching several students at once is one booking, not a clash.
- Attendance and billing are per student, so in a group session each student can attend or miss, and is billed, separately.

The tests `allowsSeveralStudentsInOneGroupSession` and `billsEachStudentInAGroupSessionSeparately` prove this on the current schema. The one business assumption is pricing: every student in a group session pays that session's rate. This is recorded in the ambiguity log for the client to confirm.
 
---

### 5. Where the free-form notes belong

**Recommendation: keep the notes out of the relational tables, as documents in a file store, with the relational database holding a reference to each session's folder.**

The notes vary widely in shape and length, nothing in the business questions queries them, and in production they would be PDF documents rather than short text. Relational tables gain nothing from holding them, and a growing body of documents would make the core tables and their backups heavier for no reporting benefit.

I compared three options:

| Option | For | Against |
|---|---|---|
| A `TEXT` or `JSONB` column in PostgreSQL | One system, one backup, transactional with the session | Documents mixed into transactional data, and awkward for PDFs |
| A separate document database (such as MongoDB) | Suits documents of varying shape | A second database to run, secure and back up, for data the centre never queries |
| Files in a document folder, referenced by `session.note_path` | Suits PDFs, keeps the database lean, one folder per session holds a group report and per-student notes | The database cannot see a moved or deleted file, and backups must include the folder |

The third option fits best. The reference keeps notes tied to their session, and the folder can later move to cloud object storage without any change to the schema. In this lab the seed writes notes as plain text files (`progress-notes/<session id>/<student>.txt`); in production the same folders would hold PDFs. If the centre later wanted to search inside notes, I would revisit this, and PostgreSQL's `JSONB` and full-text search would then be a reasonable home.
In the code, `notes/ProgressNoteStore` writes each note into its session's folder and refuses any folder outside the notes root, and `session.note_path` stores that folder; `BUILD_LOG.md`, increment 7, has the tests.
 
---

### 6. The improvement beyond the brief

I added billing statements: the views `family_billing_statement` and `family_billing_summary`. For any family and month they show every bill with the session, attendance, the rate in force on that day and the amount, plus a total. This answers the centre's first complaint, a parent disputing a bill, in one query. It also works out amounts from the same session history as the revenue report, so the two always agree, and it shows plainly any bill without an attendance record.
 
---

### 7. Known limits

- Whether a student may be billed is checked by the application, not the database (ambiguity log, item 12).
- A student's rate on a date with no session is taken from their previous session, so a rate change shows only from the next session.
- A bill cannot be changed or deleted, so correcting one would need a separate correction record, which the brief does not cover.
- The database initializer creates missing tables but does not change existing ones; schema changes to existing tables would need a migration tool such as Flyway.
- The database password is read from `.env`, which Git ignores, and held as a plain string while the program runs, because JDBC's `DriverManager` takes it that way. It is never printed or logged. In production the credentials would come from a secret manager, such as HashiCorp Vault or the cloud provider's secret store, and a connection pool would hold them, so the application would not keep the password itself.
- Seed data holds children's and guardians' personal details, so error messages name the file and record number but never repeat a row's contents. Note folders are checked to stay inside the notes root before anything is written, so a tampered `note_path` cannot place files elsewhere.
 