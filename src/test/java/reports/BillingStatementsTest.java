package reports;

import db.TestDatabase;
import notes.ProgressNoteStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import seed.SeedLoader;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

import static db.JdbcTestSupport.insertReturningId;
import static db.JdbcTestSupport.selectId;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Checks the billing statements against the seeded export. The expected totals were worked out from
 * the CSV files independently of the SQL.
 */
class BillingStatementsTest {

    private static final YearMonth FEBRUARY_2025 = YearMonth.of(2025, 2);
    private static final String OSEI_FAMILY = "osei.g@example.com";

    @TempDir
    Path notesRoot;

    private BillingStatements statements;

    @BeforeEach
    void seedTheExport() throws SQLException {
        TestDatabase.resetSchema();
        TestDatabase.applySchema();
        new SeedLoader(TestDatabase.connectionFactory(), new ProgressNoteStore(notesRoot)).load();
        statements = new BillingStatements(new ReportRunner(TestDatabase.connectionFactory()));
    }

    @Test
    void showsEachBillAtTheRateInForceOnItsDay() {
        ResultTable statement = statements.statementFor(OSEI_FAMILY, FEBRUARY_2025);

        assertEquals(List.of("50.00", "50.00", "50.00", "60.00", "60.00", "60.00", "60.00", "60.00"),
                statement.column("amount_ghs"));
    }

    @Test
    void marksANoShowThatWasBilled() {
        ResultTable statement = statements.statementFor(OSEI_FAMILY, FEBRUARY_2025);

        assertEquals(1, statement.column("attendance").stream().filter("No-show"::equals).count());
    }

    @Test
    void findsAFamilyWhateverTheEmailsLetterCase() {
        ResultTable statement = statements.statementFor("OSEI.G@EXAMPLE.COM", FEBRUARY_2025);

        assertEquals(8, statement.rows().size());
    }

    @Test
    void totalsWhatEachFamilyOwes() {
        ResultTable totals = statements.totalsFor(FEBRUARY_2025);

        assertEquals(List.of("Mr Agbeko", "Mrs Osei", "Mr Mensah", "Mrs Frimpong", "Mr Tetteh", "Mrs Quaye",
                "Mrs Iddrisu"), totals.column("family_name"));
        assertEquals(List.of("560.00", "450.00", "400.00", "320.00", "240.00", "240.00", "180.00"),
                totals.column("total_ghs"));
    }

    @Test
    void showsABillWithNoAttendanceRecordInsteadOfHidingIt() throws SQLException {
        addABillForAStudentWhoWasNotInTheSession();

        ResultTable statement = statements.statementFor(OSEI_FAMILY, FEBRUARY_2025);

        assertTrue(statement.column("attendance").contains("No attendance record"));
    }

    // Billing is checked against attendance by the application, not the database, so a direct insert
    // can create exactly the bill the statement must expose.
    private void addABillForAStudentWhoWasNotInTheSession() throws SQLException {
        try (Connection connection = TestDatabase.connectionFactory().openConnection()) {
            UUID abena = selectId(connection, "SELECT id FROM student WHERE name = ?", "Abena Osei");
            UUID someoneElsesSession = selectId(connection,
                    "SELECT a.session_id FROM attendance_records a JOIN student s ON s.id = a.student_id"
                            + " JOIN session_history h ON h.session_id = a.session_id AND h.is_current"
                            + " WHERE s.name = ? AND h.status = 'COMPLETED' ORDER BY h.start_time LIMIT 1",
                    "Esi Quaye");
            insertReturningId(connection, "INSERT INTO billing (session_id, student_id) VALUES (?, ?) RETURNING id",
                    someoneElsesSession, abena);
        }
    }
}
