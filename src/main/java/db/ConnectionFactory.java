package db;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

/**
 * Callers own each connection they open and must close it.
 */
public final class ConnectionFactory {

    private final DatabaseConfig config;
    private final String schema;

    public ConnectionFactory(DatabaseConfig config, String schema) {
        this.config = config;
        this.schema = schema;
    }

    public Connection openConnection() throws SQLException {
        Connection connection = DriverManager.getConnection(config.url(), config.user(), config.password());
        try {
            connection.setSchema(schema);
            return connection;
        } catch (SQLException exception) {
            closeAfterFailure(connection, exception);
            throw exception;
        }
    }

    private void closeAfterFailure(Connection connection, SQLException cause) {
        try {
            connection.close();
        } catch (SQLException closeFailure) {
            cause.addSuppressed(closeFailure);
        }
    }
}
