package db;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.UUID;

import static db.JdbcTestSupport.assertRejectedByConstraint;
import static db.JdbcTestSupport.assertRejectedWith;
import static db.JdbcTestSupport.insertReturningId;
import static db.JdbcTestSupport.update;
import static db.SqlStates.RESTRICT_VIOLATION;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Evidence that attendance and billing rules, including group sessions, are enforced by the database.
 */
class AttendanceAndBillingRulesTest {

    private static final String ONE_ATTENDANCE_PER_STUDENT = "uq_attendance_records_session_student";
    private static final String ONE_BILL_PER_STUDENT = "uq_billing_session_student";
    private static final String ATTENDANCE_STUDENT_LINK = "fk_attendance_records_student";

    private static final String ADD_ATTENDANCE =
            "INSERT INTO attendance_records (session_id, student_id) VALUES (?, ?) RETURNING id";
    private static final String ADD_BILL =
            "INSERT INTO billing (session_id, student_id) VALUES (?, ?) RETURNING id";

    private Connection connection;
    private UUID kojo;
    private UUID adwoa;
    private UUID session;

    @BeforeEach
    void prepareASessionAndTwoStudents() throws SQLException {
        TestDatabase.resetSchema();
        TestDatabase.applySchema();
        connection = TestDatabase.connectionFactory().openConnection();
        UUID mensahFamily = insertFamily("mensah.g@example.com");
        UUID frimpongFamily = insertFamily("frimpong.g@example.com");
        kojo = insertStudent("Kojo Mensah", mensahFamily);
        adwoa = insertStudent("Adwoa Frimpong", frimpongFamily);
        session = insertReturningId(connection, "INSERT INTO session DEFAULT VALUES RETURNING id");
    }

    @AfterEach
    void closeConnection() throws SQLException {
        // Null when setup failed before connecting; the setup failure is the error worth reporting.
        if (connection != null) {
            connection.close();
        }
    }

    @Test
    void allowsSeveralStudentsInOneGroupSession() throws SQLException {
        insertReturningId(connection, ADD_ATTENDANCE, session, kojo);

        assertDoesNotThrow(() -> insertReturningId(connection, ADD_ATTENDANCE, session, adwoa));
    }

    @Test
    void rejectsAddingTheSameStudentToASessionTwice() throws SQLException {
        insertReturningId(connection, ADD_ATTENDANCE, session, kojo);

        assertRejectedByConstraint(ONE_ATTENDANCE_PER_STUDENT,
                () -> insertReturningId(connection, ADD_ATTENDANCE, session, kojo));
    }

    @Test
    void leavesAttendanceUnknownUntilItIsRecorded() throws SQLException {
        UUID attendance = insertReturningId(connection, ADD_ATTENDANCE, session, kojo);

        assertTrue(isPresentIsNull(attendance));
    }

    @Test
    void allowsRecordingANoShow() throws SQLException {
        UUID attendance = insertReturningId(connection, ADD_ATTENDANCE, session, kojo);

        int updatedRows = update(connection,
                "UPDATE attendance_records SET is_present = FALSE WHERE id = ?", attendance);

        assertEquals(1, updatedRows);
    }

    @Test
    void rejectsAttendanceForAStudentWhoDoesNotExist() {
        UUID unknownStudent = UUID.randomUUID();

        assertRejectedByConstraint(ATTENDANCE_STUDENT_LINK,
                () -> insertReturningId(connection, ADD_ATTENDANCE, session, unknownStudent));
    }

    @Test
    void rejectsDeletingAStudentWhoHasAttendance() throws SQLException {
        insertReturningId(connection, ADD_ATTENDANCE, session, kojo);

        assertRejectedByConstraint(ATTENDANCE_STUDENT_LINK,
                () -> update(connection, "DELETE FROM student WHERE id = ?", kojo));
    }

    @Test
    void billsEachStudentInAGroupSessionSeparately() throws SQLException {
        insertReturningId(connection, ADD_BILL, session, kojo);

        assertDoesNotThrow(() -> insertReturningId(connection, ADD_BILL, session, adwoa));
    }

    @Test
    void rejectsASecondBillForTheSameStudentAndSession() throws SQLException {
        insertReturningId(connection, ADD_BILL, session, kojo);

        assertRejectedByConstraint(ONE_BILL_PER_STUDENT,
                () -> insertReturningId(connection, ADD_BILL, session, kojo));
    }

    @Test
    void rejectsChangingABill() throws SQLException {
        UUID bill = insertReturningId(connection, ADD_BILL, session, kojo);

        assertRejectedWith(RESTRICT_VIOLATION,
                () -> update(connection, "UPDATE billing SET student_id = ? WHERE id = ?", adwoa, bill));
    }

    @Test
    void rejectsDeletingABill() throws SQLException {
        UUID bill = insertReturningId(connection, ADD_BILL, session, kojo);

        assertRejectedWith(RESTRICT_VIOLATION, () -> update(connection, "DELETE FROM billing WHERE id = ?", bill));
    }

    private UUID insertFamily(String email) throws SQLException {
        return insertReturningId(connection,
                "INSERT INTO family (name, phone_number, email) VALUES (?, ?, ?) RETURNING id",
                "Guardian", "0200000000", email);
    }

    private UUID insertStudent(String name, UUID family) throws SQLException {
        return insertReturningId(connection,
                "INSERT INTO student (name, family_id) VALUES (?, ?) RETURNING id", name, family);
    }

    private boolean isPresentIsNull(UUID attendance) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT is_present IS NULL FROM attendance_records WHERE id = ?")) {
            statement.setObject(1, attendance);
            try (ResultSet rows = statement.executeQuery()) {
                if (!rows.next()) {
                    throw new IllegalStateException("No attendance record " + attendance);
                }
                return rows.getBoolean(1);
            }
        }
    }
}
