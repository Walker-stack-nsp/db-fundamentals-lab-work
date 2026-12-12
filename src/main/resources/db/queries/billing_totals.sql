-- Improvement: what every family owes for one month.
-- What it does: lists each family's number of bills and total for the month, largest first.
-- Parameters: 1 = first day of the month.
SELECT family_name,
       family_email,
       bills,
       total_ghs
FROM family_billing_summary
WHERE billing_month = ?
ORDER BY total_ghs DESC, family_name;
