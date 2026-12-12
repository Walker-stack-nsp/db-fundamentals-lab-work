package db;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static db.JdbcTestSupport.assertRejectedWith;
import static db.JdbcTestSupport.insertReturningId;
import static db.JdbcTestSupport.update;
import static db.SqlStates.RESTRICT_VIOLATION;
import static db.SqlStates.STAFF_NOT_NAMED;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Evidence that the database itself records who created a rate and who marked it outdated, and refuses
 * a rate change that names no staff member.
 */
class RateAuditTest {

    private static final String MARK_OUTDATED = "UPDATE hourly_rate SET is_outdated = TRUE WHERE id = ?";
    private static final String MARK_CURRENT = "UPDATE hourly_rate SET is_outdated = FALSE WHERE id = ?";
    private static final String AUDIT_ENTRIES_FOR =
            "SELECT action, staff_id, message FROM audit_log WHERE affected_record = ? ORDER BY created_at, action";
    private static final String CREATE = "CREATE";
    private static final String UPDATE = "UPDATE";
    private static final String AFFECTED_RECORD_PREFIX = "hourly_rate:";

    private final ActingStaff actingStaff = new ActingStaff();

    private Connection connection;
    private UUID manager;
    private UUID receptionist;
    private UUID rate;

    @BeforeEach
    void prepareARate() throws SQLException {
        TestDatabase.resetSchema();
        TestDatabase.applySchema();
        connection = TestDatabase.connectionFactory().openConnection();
        manager = insertStaff("Centre manager");
        receptionist = insertStaff("Receptionist");
        rate = insertReturningId(connection,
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
    void recordsWhoCreatedARate() throws SQLException {
        List<String> entries = auditEntries();

        assertEquals(List.of(entry(CREATE, manager, "Created the 60.00 cedi rate")), entries);
    }

    @Test
    void recordsWhoMarkedARateOutdated() throws SQLException {
        changeRateAs(receptionist, MARK_OUTDATED);

        assertEquals(entry(UPDATE, receptionist, "Marked the 60.00 cedi rate outdated"), auditEntries().get(1));
    }

    @Test
    void recordsWhoBroughtARateBackIntoUse() throws SQLException {
        changeRateAs(receptionist, MARK_OUTDATED);
        changeRateAs(manager, MARK_CURRENT);

        assertEquals(entry(UPDATE, manager, "Marked the 60.00 cedi rate current again"), auditEntries().get(2));
    }

    @Test
    void refusesARateChangeThatNamesNoStaffMember() throws SQLException {
        assertRejectedWith(STAFF_NOT_NAMED, () -> update(connection, MARK_OUTDATED, rate));

        assertEquals(1, auditEntries().size());
    }

    @Test
    void forgetsTheNamedStaffMemberWhenTheTransactionEnds() throws SQLException {
        changeRateAs(receptionist, MARK_OUTDATED);
        connection.setAutoCommit(true);

        assertRejectedWith(STAFF_NOT_NAMED, () -> update(connection, MARK_CURRENT, rate));
    }

    @Test
    void recordsNothingWhenAChangeIsRefused() throws SQLException {
        connection.setAutoCommit(false);
        actingStaff.name(connection, receptionist);

        assertRejectedWith(RESTRICT_VIOLATION,
                () -> update(connection, "UPDATE hourly_rate SET amount = 70 WHERE id = ?", rate));
        connection.rollback();

        assertEquals(1, auditEntries().size());
    }

    @Test
    void refusesToNameStaffOutsideATransaction() {
        assertThrows(IllegalStateException.class, () -> actingStaff.name(connection, manager));
    }

    private void changeRateAs(UUID staff, String change) throws SQLException {
        connection.setAutoCommit(false);
        actingStaff.name(connection, staff);
        update(connection, change, rate);
        connection.commit();
    }

    private UUID insertStaff(String name) throws SQLException {
        return insertReturningId(connection, "INSERT INTO staff (name) VALUES (?) RETURNING id", name);
    }

    private List<String> auditEntries() throws SQLException {
        List<String> entries = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(AUDIT_ENTRIES_FOR)) {
            statement.setString(1, AFFECTED_RECORD_PREFIX + rate);
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    entries.add(entry(rows.getString(1), rows.getObject(2, UUID.class), rows.getString(3)));
                }
            }
        }
        return entries;
    }

    private String entry(String action, UUID staff, String message) {
        return action + " by " + staff + ": " + message;
    }
}
