-- Business question 2: which subjects bring in the most revenue.
-- What it does: totals each subject's revenue from last month's completed sessions at the rate on each session's version.
-- Parameters: 1 = first moment of the month, 2 = first moment of the next month.
--
-- The rate comes from the session's current version, which holds the rate in force on the day it took
-- place, never a student's rate today. The rate is charged per student: every student in a group session
-- pays the session's rate (the group pricing assumption in the design rationale). So each attending
-- student adds one rate times the session length, and a group session of three brings in three times the
-- rate, matching the three bills it produces. The real session length is used rather than assuming one hour.
SELECT sub.subject_name                                                                AS subject,
       round(sum(r.amount * extract(EPOCH FROM (h.end_time - h.start_time)) / 3600), 2) AS revenue_ghs,
       count(*)                                                                        AS paid_attendances
FROM session_history h
         JOIN subject sub ON sub.id = h.subject_id
         JOIN hourly_rate r ON r.id = h.hourly_rate_id
         JOIN attendance_records a ON a.session_id = h.session_id AND a.is_present
WHERE h.is_current
  AND h.status = 'COMPLETED'
  AND h.start_time >= ?
  AND h.start_time < ?
GROUP BY sub.subject_name
ORDER BY revenue_ghs DESC, sub.subject_name;