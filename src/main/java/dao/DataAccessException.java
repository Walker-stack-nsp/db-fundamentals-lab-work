package dao;

import org.postgresql.util.PSQLException;
import org.postgresql.util.ServerErrorMessage;

import java.sql.SQLException;
import java.util.Optional;

/**
 * Wraps a database failure. When the database refused a change because of one of the schema's rules,
 * the rule's constraint name is kept so callers can explain the refusal instead of showing raw SQL errors.
 */
public class DataAccessException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final String violatedConstraint;

    public DataAccessException(String message, SQLException cause) {
        super(message + ": " + cause.getMessage(), cause);
        this.violatedConstraint = constraintNameOf(cause);
    }

    public Optional<String> violatedConstraint() {
        return Optional.ofNullable(violatedConstraint);
    }

    private static String constraintNameOf(SQLException cause) {
        if (!(cause instanceof PSQLException postgresError)) {
            return null;
        }
        ServerErrorMessage serverError = postgresError.getServerErrorMessage();
        if (serverError == null) {
            return null;
        }
        return serverError.getConstraint();
    }
}
