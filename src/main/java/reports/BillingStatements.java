package reports;

import java.time.LocalDate;
import java.time.YearMonth;

/**
 * The improvement beyond the brief: billing statements a member of staff can show a family that
 * disputes a bill.
 */
public final class BillingStatements {

    private static final String STATEMENT = "db/queries/billing_statement.sql";
    private static final String TOTALS = "db/queries/billing_totals.sql";
    private static final int FIRST_DAY_OF_MONTH = 1;

    private final ReportRunner runner;

    public BillingStatements(ReportRunner runner) {
        this.runner = runner;
    }

    public ResultTable statementFor(String familyEmail, YearMonth month) {
        return runner.run(STATEMENT, familyEmail, firstDayOf(month));
    }

    public ResultTable totalsFor(YearMonth month) {
        return runner.run(TOTALS, firstDayOf(month));
    }

    private LocalDate firstDayOf(YearMonth month) {
        return month.atDay(FIRST_DAY_OF_MONTH);
    }
}
