-- Business question 4: a session's full history, for a disputed bill.
-- What it does: lists every version of one student's session in the order it was recorded, with the rate each version charged.
-- Parameters: 1 = student name, 2 = subject name, 3 = the date the session finally took place.
--
-- The session is found through its current version (where and when it finally happened), then every
-- version of that session is listed. The change column is worked out by comparing each version with
-- the one before it, so it does not depend on the free-text reason.
WITH disputed_session AS (
    SELECT h.session_id
    FROM session_history h
    JOIN subject sub ON sub.id = h.subject_id
    JOIN attendance_records a ON a.session_id = h.session_id
    JOIN student st ON st.id = a.student_id
    WHERE h.is_current
      AND st.name = ?
      AND sub.subject_name = ?
      AND h.start_time::DATE = ?
)
SELECT row_number() OVER versions AS version,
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
JOIN disputed_session d ON d.session_id = h.session_id
JOIN hourly_rate r ON r.id = h.hourly_rate_id
JOIN staff ON staff.id = h.created_by
WINDOW versions AS (ORDER BY h.created_at)
ORDER BY h.created_at;
