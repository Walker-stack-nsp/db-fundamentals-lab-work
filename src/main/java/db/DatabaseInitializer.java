package db;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.logging.Logger;

/**
 * The whole run is one transaction, so a failure part-way through leaves the database as it was.
 */
public final class DatabaseInitializer {

    private static final Logger LOGGER = Logger.getLogger(DatabaseInitializer.class.getName());

    private final ConnectionFactory connectionFactory;
    private final String schemaResource;
    private final SqlScriptLoader scriptLoader = new SqlScriptLoader();
    private final SqlStatementSplitter statementSplitter = new SqlStatementSplitter();
    private final TableNameExtractor tableNameExtractor = new TableNameExtractor();
    private final ExistingTableReader existingTableReader = new ExistingTableReader();

    public DatabaseInitializer(ConnectionFactory connectionFactory, String schemaResource) {
        this.connectionFactory = connectionFactory;
        this.schemaResource = schemaResource;
    }

    public InitializationReport initialize() {
        List<String> statements = statementSplitter.split(scriptLoader.load(schemaResource));
        try (Connection connection = connectionFactory.openConnection()) {
            return applyInTransaction(connection, statements);
        } catch (SQLException exception) {
            throw new DatabaseInitializationException(
                    "Could not apply " + schemaResource + "; no changes were kept", exception);
        }
    }

    private InitializationReport applyInTransaction(Connection connection, List<String> statements)
            throws SQLException {
        connection.setAutoCommit(false);
        try {
            InitializationReport report = applyStatements(connection, statements);
            connection.commit();
            return report;
        } catch (SQLException | RuntimeException exception) {
            rollback(connection, exception);
            throw exception;
        }
    }

    private InitializationReport applyStatements(Connection connection, List<String> statements)
            throws SQLException {
        Set<String> tablesBeforeRun = existingTableReader.read(connection);
        List<String> createdTables = new ArrayList<>();
        List<String> existingTables = new ArrayList<>();
        for (String statement : statements) {
            Optional<String> tableName = tableNameExtractor.extract(statement);
            if (tableName.isPresent() && tablesBeforeRun.contains(tableName.get())) {
                existingTables.add(tableName.get());
            } else {
                execute(connection, statement);
                tableName.ifPresent(createdTables::add);
            }
        }
        LOGGER.info(() -> "Schema applied. Created: " + createdTables + ", already present: " + existingTables);
        return new InitializationReport(createdTables, existingTables);
    }

    // Statements come only from the schema script bundled with the application, never from user
    // input, so a plain Statement is safe here.
    private void execute(Connection connection, String statement) throws SQLException {
        try (Statement jdbcStatement = connection.createStatement()) {
            jdbcStatement.execute(statement);
        }
    }

    private void rollback(Connection connection, Exception cause) {
        try {
            connection.rollback();
        } catch (SQLException rollbackFailure) {
            cause.addSuppressed(rollbackFailure);
        }
    }
}
