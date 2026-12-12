-- Business question 1: how many sessions did each tutor deliver last month.
-- What it does: counts each tutor's completed sessions in the month, listing tutors who delivered none.
-- Parameters: 1 = first moment of the month, 2 = first moment of the next month.
--
-- Starting from tutor with a LEFT JOIN keeps tutors with no sessions; the month and status filters
-- sit inside the joined subquery, because in a WHERE clause they would drop those tutors again.
-- A session counts as delivered only if at least one student attended, so a no-show (completed,
-- student absent) is not counted, matching the export where NO_SHOW is not COMPLETED.
SELECT t.name                      AS tutor,
       count(delivered.session_id) AS completed_sessions
FROM tutor t
LEFT JOIN (
    SELECT h.session_id, h.tutor_id
    FROM session_history h
    WHERE h.is_current
      AND h.status = 'COMPLETED'
      AND h.start_time >= ?
      AND h.start_time < ?
      AND EXISTS (SELECT 1
                  FROM attendance_records a
                  WHERE a.session_id = h.session_id
                    AND a.is_present)
) delivered ON delivered.tutor_id = t.id
GROUP BY t.id, t.name
ORDER BY completed_sessions DESC, t.name;
