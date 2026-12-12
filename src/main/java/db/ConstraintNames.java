package db;

import org.postgresql.util.PSQLException;
import org.postgresql.util.ServerErrorMessage;

import java.sql.SQLException;
import java.util.Optional;

/**
 * Only the PostgreSQL driver can say which constraint refused a change. Keeping that lookup in the db
 * package means no other layer depends on the driver's own classes.
 */
public final class ConstraintNames {

    private ConstraintNames() {
    }

    public static Optional<String> violatedBy(SQLException exception) {
        if (!(exception instanceof PSQLException postgresError)) {
            return Optional.empty();
        }
        ServerErrorMessage serverError = postgresError.getServerErrorMessage();
        if (serverError == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(serverError.getConstraint());
    }
}