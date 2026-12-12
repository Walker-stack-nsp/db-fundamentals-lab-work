-- Bright Path Tutoring Centre schema (PostgreSQL 13 or later, for gen_random_uuid()).
--
-- DatabaseInitializer runs this file on every start. A CREATE TABLE runs only when its
-- table is missing; every other statement runs each time, so it must be safe to repeat
-- (IF NOT EXISTS, CREATE OR REPLACE, or DROP ... IF EXISTS before CREATE).
--
-- Increment 1: reference tables. Increment 2: sessions and their version history.
-- Increment 3: attendance and billing. Increment 4: audit log.
-- Increment 5: rate changes audited by the database itself. Increment 6: seed-ready history order.
-- Increment 10: billing statements (the improvement beyond the brief).

CREATE TABLE IF NOT EXISTS staff (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name                TEXT NOT NULL
        CONSTRAINT ck_staff_name_not_blank CHECK (btrim(name) <> ''),
    phone_number        TEXT,
    residential_address TEXT
);

CREATE TABLE IF NOT EXISTS family (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name                TEXT NOT NULL
        CONSTRAINT ck_family_name_not_blank CHECK (btrim(name) <> ''),
    -- The family is who gets billed, so there must always be a way to reach them.
    phone_number        TEXT NOT NULL,
    email               TEXT,
    residential_address TEXT
);

-- One family record per guardian email, ignoring letter case.
CREATE UNIQUE INDEX IF NOT EXISTS uq_family_email ON family (lower(email));

CREATE TABLE IF NOT EXISTS student (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name                TEXT NOT NULL
        CONSTRAINT ck_student_name_not_blank CHECK (btrim(name) <> ''),
    dob                 DATE,
    residential_address TEXT,
    -- RESTRICT: a family with students cannot be deleted, because billing reaches the
    -- family through the student.
    family_id           UUID NOT NULL
        CONSTRAINT fk_student_family REFERENCES family (id) ON DELETE RESTRICT
);

-- PostgreSQL does not index foreign keys itself; this keeps the RESTRICT check and
-- family lookups fast.
CREATE INDEX IF NOT EXISTS idx_student_family_id ON student (family_id);

CREATE TABLE IF NOT EXISTS tutor (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name                TEXT NOT NULL
        CONSTRAINT ck_tutor_name_not_blank CHECK (btrim(name) <> ''),
    residential_address TEXT,
    phone_number        TEXT
);

CREATE TABLE IF NOT EXISTS subject (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    subject_name TEXT NOT NULL
        CONSTRAINT ck_subject_name_not_blank CHECK (btrim(subject_name) <> ''),
    created_at   TIMESTAMP NOT NULL DEFAULT LOCALTIMESTAMP
);

-- "Maths" and "maths" are the same subject.
CREATE UNIQUE INDEX IF NOT EXISTS uq_subject_name ON subject (lower(subject_name));

CREATE TABLE IF NOT EXISTS hourly_rate (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    amount      NUMERIC(10, 2) NOT NULL
        CONSTRAINT ck_hourly_rate_amount_positive CHECK (amount > 0),
    created_at  TIMESTAMP NOT NULL DEFAULT LOCALTIMESTAMP,
    is_outdated BOOLEAN NOT NULL DEFAULT FALSE,
    -- RESTRICT: who created a rate must stay known for the audit trail.
    created_by  UUID NOT NULL
        CONSTRAINT fk_hourly_rate_created_by REFERENCES staff (id) ON DELETE RESTRICT,
    -- One row per amount, so the pick-list can never offer the same rate twice.
    -- An outdated amount is brought back by clearing is_outdated, not by a new row.
    CONSTRAINT uq_hourly_rate_amount UNIQUE (amount)
);

CREATE INDEX IF NOT EXISTS idx_hourly_rate_created_by ON hourly_rate (created_by);

-- A rate is final once created so past bills can always be explained.
-- Only is_outdated may change, and rows are never deleted.
CREATE OR REPLACE FUNCTION prevent_hourly_rate_change() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP = 'DELETE' THEN
        RAISE EXCEPTION 'hourly_rate % cannot be deleted; mark it outdated instead', OLD.id
            USING ERRCODE = 'restrict_violation';
    END IF;
    IF NEW.id IS DISTINCT FROM OLD.id
        OR NEW.amount IS DISTINCT FROM OLD.amount
        OR NEW.created_at IS DISTINCT FROM OLD.created_at
        OR NEW.created_by IS DISTINCT FROM OLD.created_by THEN
        RAISE EXCEPTION 'hourly_rate % is final; only is_outdated may change', OLD.id
            USING ERRCODE = 'restrict_violation';
    END IF;
    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_hourly_rate_is_final ON hourly_rate;

CREATE TRIGGER trg_hourly_rate_is_final
    BEFORE UPDATE OR DELETE ON hourly_rate
    FOR EACH ROW EXECUTE FUNCTION prevent_hourly_rate_change();

-- ---------------------------------------------------------------------------------------
-- Increment 2: sessions and their version history
-- ---------------------------------------------------------------------------------------

-- Lets one exclusion constraint compare a UUID with = and a time range with &&.
-- Installed in public so every schema, including the test schema, can use it.
CREATE EXTENSION IF NOT EXISTS btree_gist SCHEMA public;

-- The session's identity. Everything that can change lives in session_history.
CREATE TABLE IF NOT EXISTS session (
    id        UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    -- Folder holding the session's progress-note documents (ambiguity log, items 18 and 19).
    note_path TEXT,
    CONSTRAINT uq_session_note_path UNIQUE (note_path)
);

-- One row per version of a session. A reschedule or status change adds a new current row
-- and retires the previous one, so the full history of every session is kept.
CREATE TABLE IF NOT EXISTS session_history (
    id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    -- RESTRICT on every link: history is evidence for billing disputes and is never removed
    -- by deleting what it points at (ambiguity log, item 20).
    session_id     UUID NOT NULL
        CONSTRAINT fk_session_history_session REFERENCES session (id) ON DELETE RESTRICT,
    tutor_id       UUID NOT NULL
        CONSTRAINT fk_session_history_tutor REFERENCES tutor (id) ON DELETE RESTRICT,
    subject_id     UUID NOT NULL
        CONSTRAINT fk_session_history_subject REFERENCES subject (id) ON DELETE RESTRICT,
    hourly_rate_id UUID NOT NULL
        CONSTRAINT fk_session_history_hourly_rate REFERENCES hourly_rate (id) ON DELETE RESTRICT,
    status         TEXT NOT NULL
        CONSTRAINT ck_session_history_status CHECK (status IN ('PENDING', 'COMPLETED', 'CANCELLED')),
    start_time     TIMESTAMP NOT NULL,
    end_time       TIMESTAMP NOT NULL,
    created_by     UUID NOT NULL
        CONSTRAINT fk_session_history_created_by REFERENCES staff (id) ON DELETE RESTRICT,
    is_current     BOOLEAN NOT NULL DEFAULT TRUE,
    created_at     TIMESTAMP NOT NULL DEFAULT LOCALTIMESTAMP,
    reason         TEXT,
    CONSTRAINT ck_session_history_ends_after_start CHECK (end_time > start_time),
    -- Whether a cancellation is billed depends on why it happened (ambiguity log, item 13).
    CONSTRAINT ck_session_history_cancellation_has_reason
        CHECK (status <> 'CANCELLED' OR btrim(coalesce(reason, '')) <> ''),
    -- The rule the centre said must never be broken: a tutor cannot be in two places at once.
    -- Only the current version of a session holds its slot, and a cancelled session frees it.
    CONSTRAINT ex_session_history_tutor_slot EXCLUDE USING gist (
        tutor_id WITH =,
        tsrange(start_time, end_time) WITH &&
    ) WHERE (is_current AND status <> 'CANCELLED')
);

-- Exactly one current version per session; two would let a session hold two slots.
CREATE UNIQUE INDEX IF NOT EXISTS uq_session_history_one_current
    ON session_history (session_id) WHERE is_current;

-- PostgreSQL does not index foreign keys itself; these serve the RESTRICT checks and the
-- per-tutor and per-subject reports.
CREATE INDEX IF NOT EXISTS idx_session_history_session_id ON session_history (session_id);
CREATE INDEX IF NOT EXISTS idx_session_history_tutor_id ON session_history (tutor_id);
CREATE INDEX IF NOT EXISTS idx_session_history_subject_id ON session_history (subject_id);
CREATE INDEX IF NOT EXISTS idx_session_history_hourly_rate_id ON session_history (hourly_rate_id);
CREATE INDEX IF NOT EXISTS idx_session_history_created_by ON session_history (created_by);

-- A version is a record of what was true at the time. The only change allowed is retiring it
-- (is_current from TRUE to FALSE) when a newer version replaces it, and nothing is deleted.
CREATE OR REPLACE FUNCTION protect_session_history() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP = 'DELETE' THEN
        RAISE EXCEPTION 'session_history % cannot be deleted', OLD.id
            USING ERRCODE = 'restrict_violation';
    END IF;
    IF (to_jsonb(NEW) - 'is_current') IS DISTINCT FROM (to_jsonb(OLD) - 'is_current') THEN
        RAISE EXCEPTION 'session_history % is a past record; add a new version instead', OLD.id
            USING ERRCODE = 'restrict_violation';
    END IF;
    IF NEW.is_current AND NOT OLD.is_current THEN
        RAISE EXCEPTION 'session_history % cannot become current again; add a new version instead', OLD.id
            USING ERRCODE = 'restrict_violation';
    END IF;
    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_session_history_is_append_only ON session_history;

CREATE TRIGGER trg_session_history_is_append_only
    BEFORE UPDATE OR DELETE ON session_history
    FOR EACH ROW EXECUTE FUNCTION protect_session_history();

-- ---------------------------------------------------------------------------------------
-- Increment 3: attendance and billing
-- ---------------------------------------------------------------------------------------

-- One row per student per session. A group session is a session with several rows here, so
-- group tutoring needs no tables of its own (ambiguity log, item 4).
CREATE TABLE IF NOT EXISTS attendance_records (
    id         UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    -- RESTRICT: attendance is evidence for billing and reports (ambiguity log, item 20).
    session_id UUID NOT NULL
        CONSTRAINT fk_attendance_records_session REFERENCES session (id) ON DELETE RESTRICT,
    student_id UUID NOT NULL
        CONSTRAINT fk_attendance_records_student REFERENCES student (id) ON DELETE RESTRICT,
    -- NULL until the outcome is known, and for a session the tutor cancelled (ambiguity log, item 11).
    is_present BOOLEAN,
    CONSTRAINT uq_attendance_records_session_student UNIQUE (session_id, student_id)
);

-- The unique constraint above already indexes session_id as its leading column.
CREATE INDEX IF NOT EXISTS idx_attendance_records_student_id ON attendance_records (student_id);

-- One bill per student per session. The family is reached through the student, and the amount
-- comes from the rate on the session's current version (ambiguity log, items 7 and 12).
CREATE TABLE IF NOT EXISTS billing (
    id         UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    session_id UUID NOT NULL
        CONSTRAINT fk_billing_session REFERENCES session (id) ON DELETE RESTRICT,
    student_id UUID NOT NULL
        CONSTRAINT fk_billing_student REFERENCES student (id) ON DELETE RESTRICT,
    CONSTRAINT uq_billing_session_student UNIQUE (session_id, student_id)
);

CREATE INDEX IF NOT EXISTS idx_billing_student_id ON billing (student_id);

-- A bill is evidence when a family disputes it, so it is never changed or deleted
-- (ambiguity log, item 20).
CREATE OR REPLACE FUNCTION protect_billing() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'billing % is a permanent record and cannot be changed or deleted', OLD.id
        USING ERRCODE = 'restrict_violation';
END;
$$;

DROP TRIGGER IF EXISTS trg_billing_is_permanent ON billing;

CREATE TRIGGER trg_billing_is_permanent
    BEFORE UPDATE OR DELETE ON billing
    FOR EACH ROW EXECUTE FUNCTION protect_billing();

-- ---------------------------------------------------------------------------------------
-- Increment 4: audit log
-- ---------------------------------------------------------------------------------------

-- Who did what and when, for activity beyond the session changes kept in session_history
-- (ambiguity log, items 16 and 17).
CREATE TABLE IF NOT EXISTS audit_log (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    action          TEXT NOT NULL
        CONSTRAINT ck_audit_log_action CHECK (action IN ('CREATE', 'UPDATE')),
    affected_record TEXT NOT NULL
        CONSTRAINT ck_audit_log_affected_record_not_blank CHECK (btrim(affected_record) <> ''),
    message         TEXT NOT NULL
        CONSTRAINT ck_audit_log_message_not_blank CHECK (btrim(message) <> ''),
    created_at      TIMESTAMP NOT NULL DEFAULT LOCALTIMESTAMP,
    -- RESTRICT: every entry must keep naming the staff member who acted.
    staff_id        UUID NOT NULL
        CONSTRAINT fk_audit_log_staff REFERENCES staff (id) ON DELETE RESTRICT
);

CREATE INDEX IF NOT EXISTS idx_audit_log_staff_id ON audit_log (staff_id);

-- An audit trail that can be edited proves nothing, so entries are never changed or deleted.
CREATE OR REPLACE FUNCTION protect_audit_log() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'audit_log % is a permanent record and cannot be changed or deleted', OLD.id
        USING ERRCODE = 'restrict_violation';
END;
$$;

DROP TRIGGER IF EXISTS trg_audit_log_is_permanent ON audit_log;

CREATE TRIGGER trg_audit_log_is_permanent
    BEFORE UPDATE OR DELETE ON audit_log
    FOR EACH ROW EXECUTE FUNCTION protect_audit_log();

-- ---------------------------------------------------------------------------------------
-- Increment 5: rate changes audited by the database itself
-- ---------------------------------------------------------------------------------------

-- The application names the staff member acting in the current transaction, so triggers can
-- record who made a change. The name is transaction-local and cannot leak into a later change.
CREATE OR REPLACE FUNCTION set_acting_staff(staff_id UUID) RETURNS void
LANGUAGE plpgsql AS $$
BEGIN
    PERFORM set_config('bright_path.acting_staff_id', staff_id::text, true);
END;
$$;

-- Refuses the change when no staff member was named: "who changed it" must always have an answer
-- (ambiguity log, item 17).
CREATE OR REPLACE FUNCTION acting_staff_id() RETURNS UUID
LANGUAGE plpgsql AS $$
DECLARE
    named_staff TEXT := current_setting('bright_path.acting_staff_id', true);
BEGIN
    IF named_staff IS NULL OR named_staff = '' THEN
        RAISE EXCEPTION 'No staff member is named for this change; call set_acting_staff in the same transaction'
            USING ERRCODE = 'BP001';
    END IF;
    RETURN named_staff::UUID;
END;
$$;

-- A new rate is recorded against the staff member who created it. A change to is_outdated is
-- recorded against the staff member named for the transaction. No other change can reach this
-- point, because trg_hourly_rate_is_final refuses it first.
CREATE OR REPLACE FUNCTION audit_hourly_rate() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP = 'INSERT' THEN
        INSERT INTO audit_log (action, affected_record, message, staff_id)
        VALUES ('CREATE', 'hourly_rate:' || NEW.id,
                format('Created the %s cedi rate', NEW.amount), NEW.created_by);
    ELSIF NEW.is_outdated IS DISTINCT FROM OLD.is_outdated THEN
        INSERT INTO audit_log (action, affected_record, message, staff_id)
        VALUES ('UPDATE', 'hourly_rate:' || NEW.id,
                format('Marked the %s cedi rate %s', NEW.amount,
                       CASE WHEN NEW.is_outdated THEN 'outdated' ELSE 'current again' END),
                acting_staff_id());
    END IF;
    RETURN NULL;
END;
$$;

DROP TRIGGER IF EXISTS trg_hourly_rate_audit ON hourly_rate;

CREATE TRIGGER trg_hourly_rate_audit
    AFTER INSERT OR UPDATE ON hourly_rate
    FOR EACH ROW EXECUTE FUNCTION audit_hourly_rate();

-- ---------------------------------------------------------------------------------------
-- Increment 6: seed-ready history order
-- ---------------------------------------------------------------------------------------

-- LOCALTIMESTAMP is fixed for a whole transaction, so several versions written in one
-- transaction (as the seed load does) would share a created_at and their order would be lost.
-- clock_timestamp() moves on within the transaction. ALTER reaches databases created earlier.
ALTER TABLE session_history ALTER COLUMN created_at SET DEFAULT clock_timestamp()::TIMESTAMP;

-- ---------------------------------------------------------------------------------------
-- Increment 10: billing statements (the improvement beyond the brief)
-- ---------------------------------------------------------------------------------------

-- The centre's main complaint is a parent disputing a bill that staff cannot explain. This view lays
-- out every bill with the session behind it and the rate in force on that day, and works out the amount
-- from the session's own history, because billing stores no amount of its own.
CREATE OR REPLACE VIEW family_billing_statement AS
SELECT f.id                                                                        AS family_id,
       f.name                                                                      AS family_name,
       f.email                                                                     AS family_email,
       st.name                                                                     AS student,
       b.id                                                                        AS bill_id,
       b.session_id,
       date_trunc('month', h.start_time)::DATE                                     AS billing_month,
       h.start_time,
       sub.subject_name                                                            AS subject,
       t.name                                                                      AS tutor,
       -- Billing is not tied to attendance in the schema, so a bill with no attendance record is
       -- shown plainly here instead of being hidden by an inner join.
       CASE
           WHEN a.id IS NULL THEN 'No attendance record'
           WHEN a.is_present THEN 'Attended'
           WHEN NOT a.is_present THEN 'No-show'
           ELSE 'Not recorded'
       END                                                                         AS attendance,
       r.amount                                                                    AS rate_ghs,
       round(extract(EPOCH FROM (h.end_time - h.start_time)) / 3600, 2)            AS hours,
       round(r.amount * extract(EPOCH FROM (h.end_time - h.start_time)) / 3600, 2) AS amount_ghs
FROM billing b
JOIN student st ON st.id = b.student_id
JOIN family f ON f.id = st.family_id
JOIN session_history h ON h.session_id = b.session_id AND h.is_current
JOIN subject sub ON sub.id = h.subject_id
JOIN tutor t ON t.id = h.tutor_id
JOIN hourly_rate r ON r.id = h.hourly_rate_id
LEFT JOIN attendance_records a ON a.session_id = b.session_id AND a.student_id = b.student_id;

-- One line per family per month: what the family owes and how many sessions it covers.
CREATE OR REPLACE VIEW family_billing_summary AS
SELECT family_id,
       family_name,
       family_email,
       billing_month,
       count(*)        AS bills,
       sum(amount_ghs) AS total_ghs
FROM family_billing_statement
GROUP BY family_id, family_name, family_email, billing_month;
