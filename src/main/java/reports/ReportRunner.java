package reports;

import db.ConnectionFactory;
import db.SqlScriptLoader;
import db.SqlStatementSplitter;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/**
 * Runs a report query kept as a .sql file, binding every value as a parameter, so the same file is
 * both the reviewed SQL and the SQL the application executes.
 */
public final class ReportRunner {

    private static final int SINGLE_STATEMENT = 1;

    private final ConnectionFactory connectionFactory;
    private final SqlScriptLoader scriptLoader = new SqlScriptLoader();
    private final SqlStatementSplitter statementSplitter = new SqlStatementSplitter();

    public ReportRunner(ConnectionFactory connectionFactory) {
        this.connectionFactory = connectionFactory;
    }

    public ResultTable run(String queryResource, Object... parameters) {
        String query = singleStatementIn(queryResource);
        try (Connection connection = connectionFactory.openConnection();
             PreparedStatement statement = connection.prepareStatement(query)) {
            bind(statement, parameters);
            try (ResultSet rows = statement.executeQuery()) {
                return toTable(rows);
            }
        } catch (SQLException exception) {
            throw new ReportQueryException("Report query failed: " + queryResource, exception);
        }
    }

    private String singleStatementIn(String queryResource) {
        List<String> statements = statementSplitter.split(scriptLoader.load(queryResource));
        if (statements.size() != SINGLE_STATEMENT) {
            throw new ReportQueryException(queryResource + " must hold exactly one statement, found "
                    + statements.size());
        }
        return statements.get(0);
    }

    private void bind(PreparedStatement statement, Object... parameters) throws SQLException {
        for (int index = 0; index < parameters.length; index++) {
            statement.setObject(index + 1, parameters[index]);
        }
    }

    private ResultTable toTable(ResultSet rows) throws SQLException {
        ResultSetMetaData metaData = rows.getMetaData();
        List<String> columns = new ArrayList<>();
        for (int column = 1; column <= metaData.getColumnCount(); column++) {
            columns.add(metaData.getColumnLabel(column));
        }
        List<List<String>> values = new ArrayList<>();
        while (rows.next()) {
            values.add(rowValues(rows, columns.size()));
        }
        return new ResultTable(columns, values);
    }

    private List<String> rowValues(ResultSet rows, int columnCount) throws SQLException {
        List<String> row = new ArrayList<>();
        for (int column = 1; column <= columnCount; column++) {
            row.add(rows.getString(column));
        }
        return row;
    }
}
