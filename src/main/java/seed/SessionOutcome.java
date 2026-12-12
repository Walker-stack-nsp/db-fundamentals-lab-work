package seed;

/**
 * How each status in the export maps onto the schema. A no-show is a session that took place with the
 * student absent (ambiguity log, item 14), so it is COMPLETED, recorded as absent, and billed
 * (item 13). The export never says who cancelled, so a cancellation is not billed and attendance
 * stays unknown (item 11).
 */
public enum SessionOutcome {

    COMPLETED("COMPLETED", Boolean.TRUE, true, null),
    NO_SHOW("COMPLETED", Boolean.FALSE, true, null),
    CANCELLED("CANCELLED", null, false, "Cancelled; who cancelled is not stated in the source data");

    private final String sessionStatus;
    private final Boolean present;
    private final boolean billable;
    private final String reason;

    SessionOutcome(String sessionStatus, Boolean present, boolean billable, String reason) {
        this.sessionStatus = sessionStatus;
        this.present = present;
        this.billable = billable;
        this.reason = reason;
    }

    public static SessionOutcome fromSourceStatus(String sourceStatus) {
        for (SessionOutcome outcome : values()) {
            if (outcome.name().equals(sourceStatus)) {
                return outcome;
            }
        }
        throw new SeedDataException("Unexpected final status in sessions.csv: " + sourceStatus);
    }

    public String sessionStatus() {
        return sessionStatus;
    }

    public Boolean present() {
        return present;
    }

    public boolean billable() {
        return billable;
    }

    public String reason() {
        return reason;
    }
}
