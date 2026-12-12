-- Business question 3: which students are slipping on attendance.
-- What it does: lists students with at least the given number of cancelled or missed sessions last month.
-- Parameters: 1 = first moment of the month, 2 = first moment of the next month, 3 = minimum count.
--
-- Missed means the session took place (COMPLETED) and the student was recorded absent. Cancelled means
-- the session's current version is CANCELLED. Both come from the student's own attendance row, so in a
-- group session only the students concerned are counted.
SELECT st.name                                                                 AS student,
       count(*) FILTER (WHERE h.status = 'CANCELLED')                          AS cancelled,
       count(*) FILTER (WHERE h.status = 'COMPLETED' AND a.is_present = FALSE) AS missed,
       count(*)                                                                AS cancelled_or_missed
FROM attendance_records a
JOIN student st ON st.id = a.student_id
JOIN session_history h ON h.session_id = a.session_id AND h.is_current
WHERE h.start_time >= ?
  AND h.start_time < ?
  AND (h.status = 'CANCELLED' OR (h.status = 'COMPLETED' AND a.is_present = FALSE))
GROUP BY st.id, st.name
HAVING count(*) >= ?
ORDER BY cancelled_or_missed DESC, st.name;
