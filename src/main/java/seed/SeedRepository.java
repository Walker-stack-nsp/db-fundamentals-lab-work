package seed;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.UUID;

/**
 * Every SQL statement the seed load runs, kept in one place. All of them use the one connection the
 * loader opened, so the whole load stays inside its transaction, and every value is bound as a
 * parameter, never pasted into SQL.
 */
public final class SeedRepository {

    private static final String ANY_SESSION = "SELECT EXISTS (SELECT 1 FROM session)";
    private static final String INSERT_STAFF = "INSERT INTO staff (name) VALUES (?) RETURNING id";
    private static final String INSERT_TUTOR = "INSERT INTO tutor (name) VALUES (?) RETURNING id";
    private static final String INSERT_SUBJECT = "INSERT INTO subject (subject_name) VALUES (?) RETURNING id";
    private static final String INSERT_FAMILY =
            "INSERT INTO family (name, phone_number, email) VALUES (?, ?, ?) RETURNING id";
    private static final String INSERT_STUDENT = "INSERT INTO student (name, family_id) VALUES (?, ?) RETURNING id";
    private static final String INSERT_RATE =
            "INSERT INTO hourly_rate (amount, created_by) VALUES (?, ?) RETURNING id";
    private static final String INSERT_SESSION = "INSERT INTO session (id, note_path) VALUES (?, ?)";
    private static final String INSERT_VERSION =
            "INSERT INTO session_history (session_id, tutor_id, subject_id, hourly_rate_id, status,"
                    + " start_time, end_time, created_by, reason)"
                    + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)";
    private static final String RETIRE_CURRENT_VERSION =
            "UPDATE session_history SET is_current = FALSE WHERE session_id = ? AND is_current";
    private static final String INSERT_ATTENDANCE =
            "INSERT INTO attendance_records (session_id, student_id, is_present) VALUES (?, ?, ?)";
    private static final String INSERT_BILL = "INSERT INTO billing (session_id, student_id) VALUES (?, ?)";

    private final Connection connection;

    public SeedRepository(Connection connection) {
        this.connection = connection;
    }

    public boolean hasAnySession() throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(ANY_SESSION);
             ResultSet rows = statement.executeQuery()) {
            return rows.next() && rows.getBoolean(1);
        }
    }

    public UUID insertStaff(String name) throws SQLException {
        return insertReturningId(INSERT_STAFF, name);
    }

    public UUID insertTutor(String name) throws SQLException {
        return insertReturningId(INSERT_TUTOR, name);
    }

    public UUID insertSubject(String name) throws SQLException {
        return insertReturningId(INSERT_SUBJECT, name);
    }

    public UUID insertFamily(String name, String phoneNumber, String email) throws SQLException {
        return insertReturningId(INSERT_FAMILY, name, phoneNumber, email);
    }

    public UUID insertStudent(String name, UUID familyId) throws SQLException {
        return insertReturningId(INSERT_STUDENT, name, familyId);
    }

    public UUID insertRate(BigDecimal amount, UUID createdBy) throws SQLException {
        return insertReturningId(INSERT_RATE, amount, createdBy);
    }

    public void insertSession(UUID sessionId, String notePath) throws SQLException {
        execute(INSERT_SESSION, sessionId, notePath);
    }

    public void insertVersion(SessionVersion version) throws SQLException {
        execute(INSERT_VERSION,
                version.sessionId(),
                version.tutorId(),
                version.subjectId(),
                version.hourlyRateId(),
                version.status(),
                version.startTime(),
                version.endTime(),
                version.createdBy(),
                version.reason());
    }

    public void retireCurrentVersion(UUID sessionId) throws SQLException {
        execute(RETIRE_CURRENT_VERSION, sessionId);
    }

    public void insertAttendance(UUID sessionId, UUID studentId, Boolean present) throws SQLException {
        execute(INSERT_ATTENDANCE, sessionId, studentId, present);
    }

    public void insertBill(UUID sessionId, UUID studentId) throws SQLException {
        execute(INSERT_BILL, sessionId, studentId);
    }

    private UUID insertReturningId(String sql, Object... parameters) throws SQLException {
        try (PreparedStatement statement = prepare(sql, parameters);
             ResultSet rows = statement.executeQuery()) {
            if (!rows.next()) {
                throw new SeedDataException("Insert returned no id: " + sql);
            }
            return rows.getObject(1, UUID.class);
        }
    }

    private void execute(String sql, Object... parameters) throws SQLException {
        try (PreparedStatement statement = prepare(sql, parameters)) {
            statement.executeUpdate();
        }
    }

    private PreparedStatement prepare(String sql, Object... parameters) throws SQLException {
        PreparedStatement statement = connection.prepareStatement(sql);
        try {
            for (int index = 0; index < parameters.length; index++) {
                statement.setObject(index + 1, parameters[index]);
            }
            return statement;
        } catch (SQLException exception) {
            closeAfterFailure(statement, exception);
            throw exception;
        }
    }

    private void closeAfterFailure(PreparedStatement statement, SQLException cause) {
        try {
            statement.close();
        } catch (SQLException closeFailure) {
            cause.addSuppressed(closeFailure);
        }
    }
}