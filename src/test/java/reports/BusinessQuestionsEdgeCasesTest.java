package reports;

import db.TestDatabase;
import notes.ProgressNoteStore;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import seed.SeedLoader;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static db.JdbcTestSupport.insertReturningId;
import static db.JdbcTestSupport.selectId;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The cases the seeded export does not contain: students who share a name, several sessions that match
 * one description, and a group session. Each test adds what it needs to a freshly seeded schema.
 */
class BusinessQuestionsEdgeCasesTest {

    private static final YearMonth FEBRUARY_2025 = YearMonth.of(2025, 2);
    private static final long SESSION_MINUTES = 60;
    private static final String COMPLETED = "COMPLETED";
    private static final String PENDING = "PENDING";

    @TempDir
    Path notesRoot;

    private Connection connection;
    private BusinessQuestions questions;
    private UUID msOwusu;

    @BeforeEach
    void seedTheExport() throws SQLException {
        TestDatabase.resetSchema();
        TestDatabase.applySchema();
        new SeedLoader(TestDatabase.connectionFactory(), new ProgressNoteStore(notesRoot)).load();
        questions = new BusinessQuestions(new ReportRunner(TestDatabase.connectionFactory()));
        connection = TestDatabase.connectionFactory().openConnection();
        // Ms Owusu has no sessions in the export, so new sessions for her can never clash with a booking.
        msOwusu = selectId(connection, "SELECT id FROM tutor WHERE name = ?", "Ms Owusu");
    }

    @AfterEach
    void closeConnection() throws SQLException {
        // Null when setup failed before connecting; the setup failure is the error worth reporting.
        if (connection != null) {
            connection.close();
        }
    }

    @Test
    void returnsARateForEachStudentWhoSharesAName() throws SQLException {
        UUID otherFamily = insertReturningId(connection,
                "INSERT INTO family (name, phone_number, email) VALUES (?, ?, ?) RETURNING id",
                "Mrs Mensah", "0200000099", "other.mensah@example.com");
        UUID otherKojo = insertReturningId(connection,
                "INSERT INTO student (name, family_id) VALUES (?, ?) RETURNING id", "Kojo Mensah", otherFamily);
        addSession(msOwusu, "Maths", "80.00", LocalDateTime.of(2025, 2, 3, 9, 0), COMPLETED, otherKojo);

        ResultTable answer = questions.rateOn("Kojo Mensah", LocalDate.of(2025, 2, 10));

        assertEquals(Set.of("60.00", "80.00"), new HashSet<>(answer.column("rate_ghs")));
        assertEquals(Set.of("Mr Mensah", "Mrs Mensah"), new HashSet<>(answer.column("family")));
    }

    @Test
    void listsEveryMatchingSessionWithItsOwnHistory() throws SQLException {
        UUID abena = selectId(connection, "SELECT id FROM student WHERE name = ?", "Abena Osei");
        addSession(msOwusu, "Science", "60.00", LocalDateTime.of(2025, 2, 19, 9, 0), PENDING, abena);

        ResultTable answer = questions.sessionHistory("Abena Osei", "Science", LocalDate.of(2025, 2, 19));

        assertEquals(2, new HashSet<>(answer.column("session_id")).size());
        assertEquals(2, answer.column("version").stream().filter("1"::equals).count());
    }

    @Test
    void countsEachAttendingStudentInAGroupSessionAtTheSessionRate() throws SQLException {
        UUID esi = selectId(connection, "SELECT id FROM student WHERE name = ?", "Esi Quaye");
        UUID fiifi = selectId(connection, "SELECT id FROM student WHERE name = ?", "Fiifi Tetteh");
        addSession(msOwusu, "Maths", "60.00", LocalDateTime.of(2025, 2, 26, 10, 0), COMPLETED, esi, fiifi);

        ResultTable answer = questions.revenueBySubject(FEBRUARY_2025);

        // The export's Maths revenue is 340.00; two students at 60.00 for one hour add 120.00.
        int maths = answer.column("subject").indexOf("Maths");
        assertEquals("460.00", answer.column("revenue_ghs").get(maths));
    }

    private void addSession(UUID tutor, String subjectName, String rate, LocalDateTime start, String status,
                            UUID... students) throws SQLException {
        UUID session = insertReturningId(connection, "INSERT INTO session DEFAULT VALUES RETURNING id");
        insertReturningId(connection,
                "INSERT INTO session_history (session_id, tutor_id, subject_id, hourly_rate_id, status,"
                        + " start_time, end_time, created_by) VALUES (?, ?, ?, ?, ?, ?, ?, ?) RETURNING id",
                session, tutor,
                selectId(connection, "SELECT id FROM subject WHERE subject_name = ?", subjectName),
                selectId(connection, "SELECT id FROM hourly_rate WHERE amount = ?", new BigDecimal(rate)),
                status, start, start.plusMinutes(SESSION_MINUTES),
                selectId(connection, "SELECT id FROM staff WHERE name = ?", "Centre manager"));
        for (UUID student : students) {
            insertReturningId(connection,
                    "INSERT INTO attendance_records (session_id, student_id, is_present) VALUES (?, ?, ?) RETURNING id",
                    session, student, COMPLETED.equals(status) ? Boolean.TRUE : null);
        }
    }
}