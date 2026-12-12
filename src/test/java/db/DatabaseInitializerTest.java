package db;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DatabaseInitializerTest {

    private static final List<String> SCHEMA_TABLES = List.of(
            "staff", "family", "student", "tutor", "subject", "hourly_rate",
            "session", "session_history", "attendance_records", "billing", "audit_log");
    private static final String BROKEN_SCRIPT = "db/broken-schema.sql";
    private static final String TABLE_CREATED_BEFORE_FAILURE = "probe_table";
    // RESTRICT foreign keys and the billing views stop a table they use being dropped, so the test drops
    // a table that nothing refers to.
    private static final String TABLE_NOTHING_DEPENDS_ON = "audit_log";

    @BeforeEach
    void startFromAnEmptySchema() throws SQLException {
        TestDatabase.resetSchema();
    }

    @Test
    void createsEveryTableOnAnEmptyDatabase() {
        InitializationReport report = TestDatabase.applySchema();

        assertEquals(SCHEMA_TABLES, report.createdTables());
        assertTrue(report.existingTables().isEmpty());
    }

    @Test
    void createsNothingWhenEveryTableAlreadyExists() {
        TestDatabase.applySchema();

        InitializationReport secondRun = TestDatabase.applySchema();

        assertTrue(secondRun.createdTables().isEmpty());
        assertEquals(SCHEMA_TABLES, secondRun.existingTables());
    }

    @Test
    void recreatesOnlyTheTableThatIsMissing() throws SQLException {
        TestDatabase.applySchema();
        dropTable(TABLE_NOTHING_DEPENDS_ON);

        InitializationReport secondRun = TestDatabase.applySchema();

        assertEquals(List.of(TABLE_NOTHING_DEPENDS_ON), secondRun.createdTables());
        assertFalse(secondRun.existingTables().contains(TABLE_NOTHING_DEPENDS_ON));
    }

    @Test
    void keepsNoChangesWhenAStatementFails() throws SQLException {
        DatabaseInitializer brokenInitializer =
                new DatabaseInitializer(TestDatabase.connectionFactory(), BROKEN_SCRIPT);

        assertThrows(DatabaseInitializationException.class, brokenInitializer::initialize);

        assertFalse(existingTables().contains(TABLE_CREATED_BEFORE_FAILURE));
    }

    private void dropTable(String tableName) throws SQLException {
        try (Connection connection = TestDatabase.connectionFactory().openConnection();
             Statement statement = connection.createStatement()) {
            statement.execute("DROP TABLE " + tableName);
        }
    }

    private Set<String> existingTables() throws SQLException {
        try (Connection connection = TestDatabase.connectionFactory().openConnection()) {
            return new ExistingTableReader().read(connection);
        }
    }
}
