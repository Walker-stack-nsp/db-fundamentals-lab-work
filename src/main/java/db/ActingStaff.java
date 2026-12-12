package db;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.UUID;

/**
 * The database records who made an audited change by reading the staff member named in the same
 * transaction. On an auto-commit connection that name would be gone before the change ran, so it
 * is refused rather than silently lost.
 */
public final class ActingStaff {

    private static final String NAME_ACTING_STAFF = "SELECT set_acting_staff(?)";

    public void name(Connection connection, UUID staffId) throws SQLException {
        requireOpenTransaction(connection);
        try (PreparedStatement statement = connection.prepareStatement(NAME_ACTING_STAFF)) {
            statement.setObject(1, staffId);
            statement.execute();
        }
    }

    private void requireOpenTransaction(Connection connection) throws SQLException {
        if (connection.getAutoCommit()) {
            throw new IllegalStateException(
                    "Name the acting staff member inside a transaction: turn auto-commit off first");
        }
    }
}
