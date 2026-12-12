package db;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.UUID;

import static db.JdbcTestSupport.assertRejectedByConstraint;
import static db.JdbcTestSupport.assertRejectedWith;
import static db.JdbcTestSupport.insertReturningId;
import static db.JdbcTestSupport.update;
import static db.SqlStates.NOT_NULL_VIOLATION;
import static db.SqlStates.RESTRICT_VIOLATION;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

/**
 * Evidence that the audit trail can only grow: every entry names a real staff member and none can be
 * changed or removed.
 */
class AuditLogRulesTest {

    private static final String CREATE = "CREATE";
    private static final String UPDATE = "UPDATE";
    private static final String AFFECTED_RATE = "hourly_rate";
    private static final String RATE_CREATED = "Created the 60.00 cedi rate";
    private static final String ALLOWED_ACTIONS = "ck_audit_log_action";
    private static final String MESSAGE_REQUIRED = "ck_audit_log_message_not_blank";
    private static final String STAFF_LINK = "fk_audit_log_staff";

    private static final String ADD_ENTRY =
            "INSERT INTO audit_log (action, affected_record, message, staff_id) VALUES (?, ?, ?, ?) RETURNING id";

    private Connection connection;
    private UUID manager;

    @BeforeEach
    void prepareAStaffMember() throws SQLException {
        TestDatabase.resetSchema();
        TestDatabase.applySchema();
        connection = TestDatabase.connectionFactory().openConnection();
        manager = insertReturningId(connection, "INSERT INTO staff (name) VALUES (?) RETURNING id", "Centre manager");
    }

    @AfterEach
    void closeConnection() throws SQLException {
        // Null when setup failed before connecting; the setup failure is the error worth reporting.
        if (connection != null) {
            connection.close();
        }
    }

    @Test
    void recordsWhoDidWhat() {
        assertDoesNotThrow(
                () -> insertReturningId(connection, ADD_ENTRY, CREATE, AFFECTED_RATE, RATE_CREATED, manager));
    }

    @Test
    void acceptsAnUpdateEntry() {
        assertDoesNotThrow(() -> insertReturningId(connection, ADD_ENTRY,
                UPDATE, AFFECTED_RATE, "Marked the 60.00 cedi rate outdated", manager));
    }

    @Test
    void rejectsAnActionOutsideCreateAndUpdate() {
        assertRejectedByConstraint(ALLOWED_ACTIONS,
                () -> insertReturningId(connection, ADD_ENTRY, "DELETE", AFFECTED_RATE, RATE_CREATED, manager));
    }

    @Test
    void rejectsAnEntryWithABlankMessage() {
        assertRejectedByConstraint(MESSAGE_REQUIRED,
                () -> insertReturningId(connection, ADD_ENTRY, CREATE, AFFECTED_RATE, "  ", manager));
    }

    @Test
    void rejectsAnEntryThatNamesNoStaffMember() {
        assertRejectedWith(NOT_NULL_VIOLATION,
                () -> insertReturningId(connection, ADD_ENTRY, CREATE, AFFECTED_RATE, RATE_CREATED, null));
    }

    @Test
    void rejectsAnEntryForAStaffMemberWhoDoesNotExist() {
        UUID unknownStaff = UUID.randomUUID();

        assertRejectedByConstraint(STAFF_LINK,
                () -> insertReturningId(connection, ADD_ENTRY, CREATE, AFFECTED_RATE, RATE_CREATED, unknownStaff));
    }

    @Test
    void rejectsDeletingAStaffMemberWhoHasAuditEntries() throws SQLException {
        insertReturningId(connection, ADD_ENTRY, CREATE, AFFECTED_RATE, RATE_CREATED, manager);

        assertRejectedByConstraint(STAFF_LINK, () -> update(connection, "DELETE FROM staff WHERE id = ?", manager));
    }

    @Test
    void rejectsChangingAnEntry() throws SQLException {
        UUID entry = insertReturningId(connection, ADD_ENTRY, CREATE, AFFECTED_RATE, RATE_CREATED, manager);

        assertRejectedWith(RESTRICT_VIOLATION,
                () -> update(connection, "UPDATE audit_log SET message = ? WHERE id = ?", "Rewritten", entry));
    }

    @Test
    void rejectsDeletingAnEntry() throws SQLException {
        UUID entry = insertReturningId(connection, ADD_ENTRY, CREATE, AFFECTED_RATE, RATE_CREATED, manager);

        assertRejectedWith(RESTRICT_VIOLATION, () -> update(connection, "DELETE FROM audit_log WHERE id = ?", entry));
    }
}
