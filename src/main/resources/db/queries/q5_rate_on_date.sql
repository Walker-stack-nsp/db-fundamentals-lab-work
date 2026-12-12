-- Business question 5: what was a student's rate on a given date.
-- What it does: returns, for every student with the given name, the rate on their most recent session on or before the date.
-- Parameters: 1 = student name, 2 = the date.
--
-- Rates belong to sessions, not students (ambiguity log, item 6), so a date with no session takes the
-- rate of the session before it (item 8). Names are not unique, so the answer has one row per student
-- with that name, with the student's id and family to tell them apart, instead of silently picking one.
SELECT DISTINCT ON (st.id)
    st.id         AS student_id,
    st.name       AS student,
    f.name        AS family,
    r.amount      AS rate_ghs,
    h.start_time  AS from_session_at
FROM student st
    JOIN family f ON f.id = st.family_id
    JOIN attendance_records a ON a.student_id = st.id
    JOIN session_history h ON h.session_id = a.session_id AND h.is_current
    JOIN hourly_rate r ON r.id = h.hourly_rate_id
WHERE st.name = ?
  AND h.start_time::DATE <= ?
ORDER BY st.id, h.start_time DESC;