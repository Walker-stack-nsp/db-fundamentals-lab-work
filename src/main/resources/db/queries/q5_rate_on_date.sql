-- Business question 5: what was a student's rate on a given date.
-- What it does: returns the rate on the student's most recent session on or before the date.
-- Parameters: 1 = student name, 2 = the date.
--
-- Rates belong to sessions, not students (ambiguity log, item 6), so a date with no session takes the
-- rate of the session before it (item 8). The session's current version holds the rate it was booked at.
SELECT st.name       AS student,
       r.amount      AS rate_ghs,
       h.start_time  AS from_session_at
FROM student st
JOIN attendance_records a ON a.student_id = st.id
JOIN session_history h ON h.session_id = a.session_id AND h.is_current
JOIN hourly_rate r ON r.id = h.hourly_rate_id
WHERE st.name = ?
  AND h.start_time::DATE <= ?
ORDER BY h.start_time DESC
LIMIT 1;
