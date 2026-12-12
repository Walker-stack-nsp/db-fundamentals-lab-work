package dao;

import db.ConnectionFactory;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The one place the data-access layer touches JDBC. Every value is bound to a ? placeholder and never
 * pasted into SQL, and every connection, statement and result set is closed by try-with-resources, even
 * when a query fails.
 */
public final class JdbcExecutor {

    private final ConnectionFactory connectionFactory;

    public JdbcExecutor(ConnectionFactory connectionFactory) {
        this.connectionFactory = connectionFactory;
    }

    public <T> T insertReturning(String sql, RowMapper<T> mapper, Object... parameters) {
        return queryForOptional(sql, mapper, parameters)
                .orElseThrow(() -> new IllegalStateException("Insert returned no row: " + sql));
    }

    public <T> Optional<T> queryForOptional(String sql, RowMapper<T> mapper, Object... parameters) {
        List<T> results = queryForList(sql, mapper, parameters);
        if (results.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(results.get(0));
    }

    public <T> List<T> queryForList(String sql, RowMapper<T> mapper, Object... parameters) {
        try (Connection connection = connectionFactory.openConnection();
             PreparedStatement statement = prepare(connection, sql, parameters);
             ResultSet rows = statement.executeQuery()) {
            List<T> results = new ArrayList<>();
            while (rows.next()) {
                results.add(mapper.map(rows));
            }
            return results;
        } catch (SQLException exception) {
            throw new DataAccessException("Query failed", exception);
        }
    }

    public int update(String sql, Object... parameters) {
        try (Connection connection = connectionFactory.openConnection();
             PreparedStatement statement = prepare(connection, sql, parameters)) {
            return statement.executeUpdate();
        } catch (SQLException exception) {
            throw new DataAccessException("Update failed", exception);
        }
    }

    private PreparedStatement prepare(Connection connection, String sql, Object... parameters) throws SQLException {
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
