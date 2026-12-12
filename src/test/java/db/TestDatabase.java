package db;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;

public final class TestDatabase {

    // Dropped and recreated before every test, so it must never be a schema that holds real data.
    public static final String TEST_SCHEMA = "bright_path_test";
    public static final String SCHEMA_SCRIPT = "db/schema.sql";

    private TestDatabase() {
    }

    public static ConnectionFactory connectionFactory() {
        return new ConnectionFactory(DatabaseConfig.fromEnvironment(), TEST_SCHEMA);
    }

    public static void resetSchema() throws SQLException {
        DatabaseConfig config = DatabaseConfig.fromEnvironment();
        try (Connection connection = DriverManager.getConnection(config.url(), config.user(), config.password());
             Statement statement = connection.createStatement()) {
            statement.execute("DROP SCHEMA IF EXISTS " + TEST_SCHEMA + " CASCADE");
            statement.execute("CREATE SCHEMA " + TEST_SCHEMA);
        }
    }

    public static InitializationReport applySchema() {
        return new DatabaseInitializer(connectionFactory(), SCHEMA_SCRIPT).initialize();
    }
}
