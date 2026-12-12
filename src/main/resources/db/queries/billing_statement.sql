-- Improvement: a family's billing statement for one month, for answering a disputed bill.
-- What it does: lists every bill for the family in the month with the session, attendance, rate in force and amount.
-- Parameters: 1 = family email (any letter case), 2 = first day of the month.
SELECT student,
       start_time,
       subject,
       tutor,
       attendance,
       rate_ghs,
       hours,
       amount_ghs
FROM family_billing_statement
WHERE lower(family_email) = lower(?)
  AND billing_month = ?
ORDER BY start_time, student;
