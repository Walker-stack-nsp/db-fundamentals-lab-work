package db;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.regex.Pattern;

public final class TestDatabase {

    // Dropped and recreated before every test, so it must never be a schema that holds real data.
    public static final String TEST_SCHEMA = "bright_path_test";
    public static final String SCHEMA_SCRIPT = "db/schema.sql";
    private static final String PUBLIC_SCHEMA = "public";
    private static final Pattern SAFE_SCHEMA_NAME = Pattern.compile("[a-z_]+");

    private TestDatabase() {
    }

    public static ConnectionFactory connectionFactory() {
        return new ConnectionFactory(DatabaseConfig.fromEnvironment(), TEST_SCHEMA);
    }

    // DDL cannot bind a schema name as a parameter, so the name is written into the SQL. It is checked
    // first so that a future edit can neither inject SQL nor point the reset at the application's data.
    public static void resetSchema() throws SQLException {
        String schema = requireDisposableSchema(TEST_SCHEMA);
        DatabaseConfig config = DatabaseConfig.fromEnvironment();
        try (Connection connection = DriverManager.getConnection(config.url(), config.user(), config.password());
             Statement statement = connection.createStatement()) {
            statement.execute("DROP SCHEMA IF EXISTS " + schema + " CASCADE");
            statement.execute("CREATE SCHEMA " + schema);
        }
    }

    public static InitializationReport applySchema() {
        return new DatabaseInitializer(connectionFactory(), SCHEMA_SCRIPT).initialize();
    }

    private static String requireDisposableSchema(String schema) {
        if (!SAFE_SCHEMA_NAME.matcher(schema).matches() || PUBLIC_SCHEMA.equals(schema)) {
            throw new IllegalStateException("Refusing to drop schema '" + schema + "'");
        }
        return schema;
    }
}