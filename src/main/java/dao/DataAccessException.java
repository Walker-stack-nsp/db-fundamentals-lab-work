package dao;

import db.ConstraintNames;

import java.sql.SQLException;
import java.util.Optional;

/**
 * Wraps a database failure. The raw driver text stays on the cause, where logs can reach it; callers
 * see a plain message and, when one of the schema's rules refused the change, that rule's name, so
 * they can explain the refusal without showing SQL.
 */
public class DataAccessException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final String violatedConstraint;

    public DataAccessException(String message, SQLException cause) {
        this(message, cause, ConstraintNames.violatedBy(cause).orElse(null));
    }

    private DataAccessException(String message, SQLException cause, String violatedConstraint) {
        super(describe(message, violatedConstraint), cause);
        this.violatedConstraint = violatedConstraint;
    }

    public Optional<String> violatedConstraint() {
        return Optional.ofNullable(violatedConstraint);
    }

    private static String describe(String message, String violatedConstraint) {
        if (violatedConstraint == null) {
            return message;
        }
        return message + ": refused by rule " + violatedConstraint;
    }
}