package reports;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;

/**
 * The five questions the centre's database must answer, each backed by an annotated query in
 * src/main/resources/db/queries.
 */
public final class BusinessQuestions {

    private static final String COMPLETED_SESSIONS_PER_TUTOR = "db/queries/q1_completed_sessions_per_tutor.sql";
    private static final String REVENUE_BY_SUBJECT = "db/queries/q2_revenue_by_subject.sql";
    private static final String STUDENTS_SLIPPING_ON_ATTENDANCE = "db/queries/q3_students_slipping_on_attendance.sql";
    private static final String SESSION_HISTORY = "db/queries/q4_session_history.sql";
    private static final String RATE_ON_DATE = "db/queries/q5_rate_on_date.sql";
    private static final int FIRST_DAY_OF_MONTH = 1;
    private static final int ONE_MONTH = 1;

    private final ReportRunner runner;

    public BusinessQuestions(ReportRunner runner) {
        this.runner = runner;
    }

    public ResultTable completedSessionsPerTutor(YearMonth month) {
        return runner.run(COMPLETED_SESSIONS_PER_TUTOR, startOf(month), startOf(month.plusMonths(ONE_MONTH)));
    }

    public ResultTable revenueBySubject(YearMonth month) {
        return runner.run(REVENUE_BY_SUBJECT, startOf(month), startOf(month.plusMonths(ONE_MONTH)));
    }

    public ResultTable studentsSlippingOnAttendance(YearMonth month, int minimumCancelledOrMissed) {
        return runner.run(STUDENTS_SLIPPING_ON_ATTENDANCE,
                startOf(month), startOf(month.plusMonths(ONE_MONTH)), minimumCancelledOrMissed);
    }

    public ResultTable sessionHistory(String studentName, String subjectName, LocalDate tookPlaceOn) {
        return runner.run(SESSION_HISTORY, studentName, subjectName, tookPlaceOn);
    }

    public ResultTable rateOn(String studentName, LocalDate date) {
        return runner.run(RATE_ON_DATE, studentName, date);
    }

    private LocalDateTime startOf(YearMonth month) {
        return month.atDay(FIRST_DAY_OF_MONTH).atStartOfDay();
    }
}
