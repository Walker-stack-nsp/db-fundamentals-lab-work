package reports;

import db.TestDatabase;
import notes.ProgressNoteStore;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import seed.SeedLoader;

import java.nio.file.Path;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Checks each business question against the seeded export. The expected answers were worked out from
 * the CSV files independently of the SQL.
 */
class BusinessQuestionsTest {

    private static final YearMonth FEBRUARY_2025 = YearMonth.of(2025, 2);
    private static final int SLIPPING_THRESHOLD = 2;

    @TempDir
    static Path notesRoot;

    private static BusinessQuestions questions;

    @BeforeAll
    static void seedTheExportOnce() throws SQLException {
        TestDatabase.resetSchema();
        TestDatabase.applySchema();
        new SeedLoader(TestDatabase.connectionFactory(), new ProgressNoteStore(notesRoot)).load();
        questions = new BusinessQuestions(new ReportRunner(TestDatabase.connectionFactory()));
    }

    @Test
    void countsEachTutorsCompletedSessionsIncludingATutorWithNone() {
        ResultTable answer = questions.completedSessionsPerTutor(FEBRUARY_2025);

        assertEquals(List.of("Mr Adjei", "Mr Tetteh", "Ms Bonsu", "Ms Owusu"), answer.column("tutor"));
        assertEquals(List.of("13", "12", "7", "0"), answer.column("completed_sessions"));
    }

    @Test
    void totalsRevenueBySubjectAtTheRateOnEachSessionDate() {
        ResultTable answer = questions.revenueBySubject(FEBRUARY_2025);

        assertEquals(List.of("English", "Science", "French", "Maths"), answer.column("subject"));
        assertEquals(List.of("700.00", "620.00", "440.00", "340.00"), answer.column("revenue_ghs"));
    }

    @Test
    void findsTheStudentSlippingOnAttendance() {
        ResultTable answer = questions.studentsSlippingOnAttendance(FEBRUARY_2025, SLIPPING_THRESHOLD);

        assertEquals(List.of("Selorm Agbeko"), answer.column("student"));
        assertEquals(List.of("2"), answer.column("cancelled"));
        assertEquals(List.of("2"), answer.column("missed"));
    }

    @Test
    void reconstructsTheDisputedSessionWithEveryRescheduleAndRate() {
        ResultTable answer = questions.sessionHistory("Abena Osei", "Science", LocalDate.of(2025, 2, 19));

        assertEquals(List.of("Booked", "Rescheduled", "Rescheduled", "Marked COMPLETED"), answer.column("change"));
        assertEquals(List.of("2025-02-12 18:00:00", "2025-02-13 18:00:00", "2025-02-19 18:00:00",
                "2025-02-19 18:00:00"), answer.column("start_time"));
        assertEquals(List.of("50.00", "50.00", "60.00", "60.00"), answer.column("rate_ghs"));
    }

    @Test
    void takesTheRateFromTheMostRecentSessionOnOrBeforeTheDate() {
        ResultTable answer = questions.rateOn("Kojo Mensah", LocalDate.of(2025, 2, 10));

        assertEquals(List.of("60.00"), answer.column("rate_ghs"));
        assertEquals(List.of("2025-02-06 17:00:00"), answer.column("from_session_at"));
    }
}
