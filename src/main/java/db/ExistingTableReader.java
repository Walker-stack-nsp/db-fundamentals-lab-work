package db;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.HashSet;
import java.util.Set;

public final class ExistingTableReader {

    private static final String[] TABLE_TYPES = {"TABLE"};
    private static final String ANY_TABLE_NAME = "%";
    private static final String TABLE_NAME_COLUMN = "TABLE_NAME";
    private static final String UNDERSCORE = "_";
    private static final String PERCENT = "%";

    public Set<String> read(Connection connection) throws SQLException {
        DatabaseMetaData metaData = connection.getMetaData();
        String schemaPattern = escapeForPattern(connection.getSchema(), metaData.getSearchStringEscape());
        Set<String> tableNames = new HashSet<>();
        try (ResultSet tables = metaData.getTables(connection.getCatalog(), schemaPattern, ANY_TABLE_NAME, TABLE_TYPES)) {
            while (tables.next()) {
                tableNames.add(tables.getString(TABLE_NAME_COLUMN));
            }
        }
        return tableNames;
    }

    // Metadata lookups treat _ and % as wildcards, so bright_path_test would also match brightXpath_test.
    private String escapeForPattern(String schema, String escape) {
        return schema
                .replace(escape, escape + escape)
                .replace(UNDERSCORE, escape + UNDERSCORE)
                .replace(PERCENT, escape + PERCENT);
    }
}
