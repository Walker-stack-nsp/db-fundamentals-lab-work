package seed;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Finds the rate in force for a student on a session date, because the export only shows today's
 * rate (business questions 2 and 4 depend on the rate at the time).
 */
public final class RateResolver {

    private final Map<String, RateChange> changesByStudent = new HashMap<>();

    public RateResolver(List<RateChange> rateChanges) {
        for (RateChange change : rateChanges) {
            if (changesByStudent.putIfAbsent(change.studentName(), change) != null) {
                throw new SeedDataException("More than one rate change for " + change.studentName()
                        + "; the loader supports one change per student");
            }
        }
    }

    public BigDecimal rateFor(SessionRow row) {
        RateChange change = changesByStudent.get(row.studentName());
        if (change == null) {
            return row.currentRate();
        }
        LocalDate sessionDate = row.scheduledFor().toLocalDate();
        if (sessionDate.isBefore(change.effectiveFrom())) {
            return change.oldRate();
        }
        return change.newRate();
    }
}
