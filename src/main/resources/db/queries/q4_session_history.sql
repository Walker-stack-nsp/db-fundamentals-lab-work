-- Business question 4: a session's full history, for a disputed bill.
-- What it does: lists every version of each session matching the student, subject and date, in the order recorded, with the rate each version charged.
-- Parameters: 1 = student name, 2 = subject name, 3 = the date the session finally took place.
--
-- A name, subject and date can match more than one session (two Science sessions that day, or two
-- students who share a name), so every match is returned rather than one picked at random. Each match
-- has its own numbered history, and session_id tells them apart. The session is found through its
-- current version (where and when it finally happened). The change column compares each version with
-- the one before it in the same session, so it does not depend on the free-text reason.
WITH disputed_sessions AS (
    SELECT DISTINCT h.session_id
    FROM session_history h
             JOIN subject sub ON sub.id = h.subject_id
             JOIN attendance_records a ON a.session_id = h.session_id
             JOIN student st ON st.id = a.student_id
    WHERE h.is_current
      AND st.name = ?
      AND sub.subject_name = ?
      AND h.start_time::DATE = ?
    )
SELECT h.session_id,
       row_number() OVER versions AS version,
    CASE
        WHEN lag(h.start_time) OVER versions IS NULL THEN 'Booked'
           WHEN lag(h.start_time) OVER versions <> h.start_time THEN 'Rescheduled'
           ELSE 'Marked ' || h.status
END                          AS change,
       h.status,
       h.start_time,
       h.end_time,
       r.amount                     AS rate_ghs,
       h.reason,
       staff.name                   AS changed_by,
       h.created_at                 AS changed_at,
       h.is_current
FROM session_history h
JOIN disputed_sessions d ON d.session_id = h.session_id
JOIN hourly_rate r ON r.id = h.hourly_rate_id
JOIN staff ON staff.id = h.created_by
WINDOW versions AS (PARTITION BY h.session_id ORDER BY h.created_at)
ORDER BY h.session_id, h.created_at;