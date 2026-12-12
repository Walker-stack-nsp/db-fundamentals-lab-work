package db;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.UUID;

import static db.JdbcTestSupport.assertRejectedByConstraint;
import static db.JdbcTestSupport.assertRejectedWith;
import static db.JdbcTestSupport.insertReturningId;
import static db.JdbcTestSupport.update;
import static db.SqlStates.CHECK_VIOLATION;
import static db.SqlStates.RESTRICT_VIOLATION;
import static db.SqlStates.UNIQUE_VIOLATION;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Evidence that the business rules on the reference tables are enforced by the database itself.
 */
class ReferenceSchemaRulesTest {

    private static final BigDecimal SIXTY_CEDIS = new BigDecimal("60.00");
    // PostgreSQL 18 reports a RESTRICT foreign key with SQLSTATE 23001 and earlier versions with 23503,
    // so this rule is checked by the constraint that fired rather than by the code.
    private static final String STUDENT_FAMILY_LINK = "fk_student_family";

    private Connection connection;

    @BeforeEach
    void openConnectionToAFreshSchema() throws SQLException {
        TestDatabase.resetSchema();
        TestDatabase.applySchema();
        connection = TestDatabase.connectionFactory().openConnection();
    }

    @AfterEach
    void closeConnection() throws SQLException {
        // Null when setup failed before connecting; the setup failure is the error worth reporting.
        if (connection != null) {
            connection.close();
        }
    }

    @Test
    void rejectsASecondRateWithTheSameAmount() throws SQLException {
        UUID manager = insertStaff();
        insertRate(SIXTY_CEDIS, manager);

        assertRejectedWith(UNIQUE_VIOLATION, () -> insertRate(SIXTY_CEDIS, manager));
    }

    @Test
    void rejectsARateThatIsNotPositive() throws SQLException {
        UUID manager = insertStaff();

        assertRejectedWith(CHECK_VIOLATION, () -> insertRate(BigDecimal.ZERO, manager));
    }

    @Test
    void rejectsChangingTheAmountOfAnExistingRate() throws SQLException {
        UUID rate = insertRate(SIXTY_CEDIS, insertStaff());

        assertRejectedWith(RESTRICT_VIOLATION,
                () -> update(connection, "UPDATE hourly_rate SET amount = 70 WHERE id = ?", rate));
    }

    @Test
    void allowsMarkingARateOutdated() throws SQLException {
        UUID manager = insertStaff();
        UUID rate = insertRate(SIXTY_CEDIS, manager);
        connection.setAutoCommit(false);
        new ActingStaff().name(connection, manager);

        int updatedRows = update(connection, "UPDATE hourly_rate SET is_outdated = TRUE WHERE id = ?", rate);
        connection.commit();

        assertEquals(1, updatedRows);
    }

    @Test
    void rejectsDeletingARate() throws SQLException {
        UUID rate = insertRate(SIXTY_CEDIS, insertStaff());

        assertRejectedWith(RESTRICT_VIOLATION,
                () -> update(connection, "DELETE FROM hourly_rate WHERE id = ?", rate));
    }

    @Test
    void rejectsDeletingAFamilyThatStillHasStudents() throws SQLException {
        UUID family = insertFamily("mensah.g@example.com");
        insertStudent("Kojo Mensah", family);

        assertRejectedByConstraint(STUDENT_FAMILY_LINK,
                () -> update(connection, "DELETE FROM family WHERE id = ?", family));
    }

    @Test
    void rejectsTheSameFamilyEmailInDifferentLetterCase() throws SQLException {
        insertFamily("tetteh.g@example.com");

        assertRejectedWith(UNIQUE_VIOLATION, () -> insertFamily("TETTEH.G@example.com"));
    }

    @Test
    void rejectsTheSameSubjectInDifferentLetterCase() throws SQLException {
        insertSubject("Maths");

        assertRejectedWith(UNIQUE_VIOLATION, () -> insertSubject("maths"));
    }

    @Test
    void rejectsABlankStudentName() throws SQLException {
        UUID family = insertFamily("osei.g@example.com");

        assertRejectedWith(CHECK_VIOLATION, () -> insertStudent("   ", family));
    }

    private UUID insertStaff() throws SQLException {
        return insertReturningId(connection, "INSERT INTO staff (name) VALUES (?) RETURNING id", "Centre manager");
    }

    private UUID insertRate(BigDecimal amount, UUID createdBy) throws SQLException {
        return insertReturningId(connection,
                "INSERT INTO hourly_rate (amount, created_by) VALUES (?, ?) RETURNING id", amount, createdBy);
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

    private UUID insertSubject(String name) throws SQLException {
        return insertReturningId(connection,
                "INSERT INTO subject (subject_name) VALUES (?) RETURNING id", name);
    }
}
