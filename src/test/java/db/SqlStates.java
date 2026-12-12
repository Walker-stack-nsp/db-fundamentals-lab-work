package db;

public final class SqlStates {

    public static final String NOT_NULL_VIOLATION = "23502";
    public static final String UNIQUE_VIOLATION = "23505";
    public static final String FOREIGN_KEY_VIOLATION = "23503";
    public static final String CHECK_VIOLATION = "23514";
    public static final String RESTRICT_VIOLATION = "23001";
    public static final String EXCLUSION_VIOLATION = "23P01";
    // Raised by acting_staff_id() in schema.sql when a change names no staff member.
    public static final String STAFF_NOT_NAMED = "BP001";

    private SqlStates() {
    }
}
