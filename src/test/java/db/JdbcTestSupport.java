package db;

import org.junit.jupiter.api.function.Executable;
import org.postgresql.util.PSQLException;
import org.postgresql.util.ServerErrorMessage;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

public final class JdbcTestSupport {

    private JdbcTestSupport() {
    }

    public static UUID insertReturningId(Connection connection, String sql, Object... parameters)
            throws SQLException {
        return readFirstId(connection, sql, parameters);
    }

    public static UUID selectId(Connection connection, String sql, Object... parameters) throws SQLException {
        return readFirstId(connection, sql, parameters);
    }

    public static int update(Connection connection, String sql, Object... parameters) throws SQLException {
        try (PreparedStatement statement = prepare(connection, sql, parameters)) {
            return statement.executeUpdate();
        }
    }

    public static void assertRejectedWith(String expectedSqlState, Executable action) {
        SQLException rejection = assertThrows(SQLException.class, action);
        assertEquals(expectedSqlState, rejection.getSQLState(), rejection.getMessage());
    }

    public static void assertRejectedByConstraint(String expectedConstraint, Executable action) {
        PSQLException rejection = assertThrows(PSQLException.class, action);
        ServerErrorMessage serverError = rejection.getServerErrorMessage();
        assertNotNull(serverError, rejection.getMessage());
        assertEquals(expectedConstraint, serverError.getConstraint(), rejection.getMessage());
    }

    private static UUID readFirstId(Connection connection, String sql, Object... parameters)
            throws SQLException {
        try (PreparedStatement statement = prepare(connection, sql, parameters);
             ResultSet rows = statement.executeQuery()) {
            if (!rows.next()) {
                throw new IllegalStateException("Query returned no id: " + sql);
            }
            return rows.getObject(1, UUID.class);
        }
    }

    private static PreparedStatement prepare(Connection connection, String sql, Object... parameters)
            throws SQLException {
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

    private static void closeAfterFailure(PreparedStatement statement, SQLException cause) {
        try {
            statement.close();
        } catch (SQLException closeFailure) {
            cause.addSuppressed(closeFailure);
        }
    }
}
