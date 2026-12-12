package db;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.UUID;

import static db.JdbcTestSupport.assertRejectedWith;
import static db.JdbcTestSupport.insertReturningId;
import static db.JdbcTestSupport.selectId;
import static db.JdbcTestSupport.update;
import static db.SqlStates.CHECK_VIOLATION;
import static db.SqlStates.EXCLUSION_VIOLATION;
import static db.SqlStates.RESTRICT_VIOLATION;
import static db.SqlStates.UNIQUE_VIOLATION;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

/**
 * Evidence that the session rules, above all "a tutor is never double-booked", are enforced by the
 * database itself and not left to the application.
 */
class SessionSchemaRulesTest {

    private static final String PENDING = "PENDING";
    private static final String COMPLETED = "COMPLETED";
    private static final String CANCELLED = "CANCELLED";
    private static final long SESSION_MINUTES = 60;
    private static final LocalDateTime FEB_25_AT_1300 = LocalDateTime.of(2025, 2, 25, 13, 0);
    private static final LocalDateTime FEB_25_AT_1330 = LocalDateTime.of(2025, 2, 25, 13, 30);
    private static final LocalDateTime FEB_25_AT_1400 = LocalDateTime.of(2025, 2, 25, 14, 0);
    private static final LocalDateTime FEB_25_AT_1500 = LocalDateTime.of(2025, 2, 25, 15, 0);
    private static final String TUTOR_CANCELLED = "Tutor unwell";

    private static final String INSERT_VERSION =
            "INSERT INTO session_history (session_id, tutor_id, subject_id, hourly_rate_id, status,"
                    + " start_time, end_time, created_by, reason)"
                    + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?) RETURNING id";
    private static final String RETIRE_CURRENT_VERSION =
            "UPDATE session_history SET is_current = FALSE WHERE session_id = ? AND is_current";

    private Connection connection;
    private UUID manager;
    private UUID mrAdjei;
    private UUID msBonsu;
    private UUID maths;
    private UUID sixtyCedis;

    @BeforeEach
    void prepareReferenceData() throws SQLException {
        TestDatabase.resetSchema();
        TestDatabase.applySchema();
        connection = TestDatabase.connectionFactory().openConnection();
        manager = insertReturningId(connection, "INSERT INTO staff (name) VALUES (?) RETURNING id", "Centre manager");
        mrAdjei = insertReturningId(connection, "INSERT INTO tutor (name) VALUES (?) RETURNING id", "Mr Adjei");
        msBonsu = insertReturningId(connection, "INSERT INTO tutor (name) VALUES (?) RETURNING id", "Ms Bonsu");
        maths = insertReturningId(connection, "INSERT INTO subject (subject_name) VALUES (?) RETURNING id", "Maths");
        sixtyCedis = insertReturningId(connection,
                "INSERT INTO hourly_rate (amount, created_by) VALUES (?, ?) RETURNING id",
                new BigDecimal("60.00"), manager);
    }

    @AfterEach
    void closeConnection() throws SQLException {
        // Null when setup failed before connecting; the setup failure is the error worth reporting.
        if (connection != null) {
            connection.close();
        }
    }

    @Test
    void rejectsTheDoubleBookingFoundInTheSeedData() throws SQLException {
        book(mrAdjei, FEB_25_AT_1300);

        assertRejectedWith(EXCLUSION_VIOLATION, () -> book(mrAdjei, FEB_25_AT_1300));
    }

    @Test
    void rejectsABookingThatOverlapsPartOfAnotherSlot() throws SQLException {
        book(mrAdjei, FEB_25_AT_1300);

        assertRejectedWith(EXCLUSION_VIOLATION, () -> book(mrAdjei, FEB_25_AT_1330));
    }

    @Test
    void allowsBackToBackSessionsForTheSameTutor() throws SQLException {
        book(mrAdjei, FEB_25_AT_1300);

        assertDoesNotThrow(() -> book(mrAdjei, FEB_25_AT_1400));
    }

    @Test
    void allowsTwoTutorsToTeachInTheSameSlot() throws SQLException {
        book(mrAdjei, FEB_25_AT_1300);

        assertDoesNotThrow(() -> book(msBonsu, FEB_25_AT_1300));
    }

    @Test
    void freesTheSlotWhenASessionIsCancelled() throws SQLException {
        UUID session = book(mrAdjei, FEB_25_AT_1300);
        addVersion(session, mrAdjei, FEB_25_AT_1300, CANCELLED, TUTOR_CANCELLED);

        assertDoesNotThrow(() -> book(mrAdjei, FEB_25_AT_1300));
    }

    @Test
    void freesTheOldSlotWhenASessionIsRescheduled() throws SQLException {
        UUID session = book(mrAdjei, FEB_25_AT_1300);
        addVersion(session, mrAdjei, FEB_25_AT_1500, PENDING, null);

        assertDoesNotThrow(() -> book(mrAdjei, FEB_25_AT_1300));
    }

    @Test
    void keepsACompletedSessionInItsSlot() throws SQLException {
        UUID session = book(mrAdjei, FEB_25_AT_1300);
        addVersion(session, mrAdjei, FEB_25_AT_1300, COMPLETED, null);

        assertRejectedWith(EXCLUSION_VIOLATION, () -> book(mrAdjei, FEB_25_AT_1300));
    }

    @Test
    void rejectsASecondCurrentVersionOfTheSameSession() throws SQLException {
        UUID session = book(mrAdjei, FEB_25_AT_1300);

        assertRejectedWith(UNIQUE_VIOLATION,
                () -> insertVersion(session, msBonsu, FEB_25_AT_1500, PENDING, null));
    }

    @Test
    void rejectsASessionThatEndsBeforeItStarts() throws SQLException {
        UUID session = insertReturningId(connection, "INSERT INTO session DEFAULT VALUES RETURNING id");

        assertRejectedWith(CHECK_VIOLATION, () -> insertReturningId(connection, INSERT_VERSION,
                session, mrAdjei, maths, sixtyCedis, PENDING, FEB_25_AT_1400, FEB_25_AT_1300, manager, null));
    }

    @Test
    void rejectsAStatusOutsideTheAgreedList() throws SQLException {
        UUID session = insertReturningId(connection, "INSERT INTO session DEFAULT VALUES RETURNING id");

        assertRejectedWith(CHECK_VIOLATION,
                () -> insertVersion(session, mrAdjei, FEB_25_AT_1300, "RESCHEDULED", null));
    }

    @Test
    void rejectsACancellationWithoutAReason() throws SQLException {
        UUID session = book(mrAdjei, FEB_25_AT_1300);

        assertRejectedWith(CHECK_VIOLATION,
                () -> addVersion(session, mrAdjei, FEB_25_AT_1300, CANCELLED, null));
    }

    @Test
    void rejectsEditingAPastVersion() throws SQLException {
        UUID session = book(mrAdjei, FEB_25_AT_1300);

        assertRejectedWith(RESTRICT_VIOLATION, () -> update(connection,
                "UPDATE session_history SET start_time = ? WHERE session_id = ?", FEB_25_AT_1500, session));
    }

    @Test
    void rejectsMakingARetiredVersionCurrentAgain() throws SQLException {
        UUID session = book(mrAdjei, FEB_25_AT_1300);
        UUID firstVersion = currentVersionId(session);
        addVersion(session, mrAdjei, FEB_25_AT_1500, PENDING, null);
        update(connection, RETIRE_CURRENT_VERSION, session);

        assertRejectedWith(RESTRICT_VIOLATION, () -> update(connection,
                "UPDATE session_history SET is_current = TRUE WHERE id = ?", firstVersion));
    }

    @Test
    void rejectsDeletingHistory() throws SQLException {
        UUID session = book(mrAdjei, FEB_25_AT_1300);

        assertRejectedWith(RESTRICT_VIOLATION,
                () -> update(connection, "DELETE FROM session_history WHERE session_id = ?", session));
    }

    @Test
    void rejectsTwoSessionsSharingANotesFolder() throws SQLException {
        String folder = "notes/2025-02-25-maths";
        insertReturningId(connection, "INSERT INTO session (note_path) VALUES (?) RETURNING id", folder);

        assertRejectedWith(UNIQUE_VIOLATION, () -> insertReturningId(connection,
                "INSERT INTO session (note_path) VALUES (?) RETURNING id", folder));
    }

    private UUID book(UUID tutor, LocalDateTime start) throws SQLException {
        UUID session = insertReturningId(connection, "INSERT INTO session DEFAULT VALUES RETURNING id");
        insertVersion(session, tutor, start, PENDING, null);
        return session;
    }

    // The old version is retired before the new one is added, so the session never has two
    // current versions and never holds two slots, even for a moment.
    private void addVersion(UUID session, UUID tutor, LocalDateTime start, String status, String reason)
            throws SQLException {
        update(connection, RETIRE_CURRENT_VERSION, session);
        insertVersion(session, tutor, start, status, reason);
    }

    private void insertVersion(UUID session, UUID tutor, LocalDateTime start, String status, String reason)
            throws SQLException {
        insertReturningId(connection, INSERT_VERSION, session, tutor, maths, sixtyCedis, status,
                start, start.plusMinutes(SESSION_MINUTES), manager, reason);
    }

    private UUID currentVersionId(UUID session) throws SQLException {
        return selectId(connection, "SELECT id FROM session_history WHERE session_id = ? AND is_current", session);
    }
}
