package seed;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Finds the rate in force for a student on a session date, because the export only shows today's
 * rate (business questions 2 and 4 depend on the rate at the time). A student can have any number of
 * rate changes; they are applied in date order, whatever their order in the file.
 */
public final class RateResolver {

    private static final int FIRST_CHANGE = 0;

    private final Map<String, List<RateChange>> changesByStudent = new HashMap<>();

    public RateResolver(List<RateChange> rateChanges) {
        for (RateChange change : rateChanges) {
            changesByStudent.computeIfAbsent(change.studentName(), name -> new ArrayList<>()).add(change);
        }
        for (List<RateChange> changes : changesByStudent.values()) {
            changes.sort(Comparator.comparing(RateChange::effectiveFrom));
        }
    }

    public BigDecimal rateFor(SessionRow row) {
        return rateFor(row.studentName(), row.scheduledFor().toLocalDate(), row.currentRate());
    }

    public BigDecimal rateFor(String studentName, LocalDate sessionDate, BigDecimal currentRate) {
        List<RateChange> changesInDateOrder = changesByStudent.get(studentName);
        if (changesInDateOrder == null) {
            return currentRate;
        }
        return rateOn(changesInDateOrder, sessionDate);
    }

    // Before the first change the student paid that change's old rate. From then on, the latest change
    // that had taken effect by the session date applies.
    private BigDecimal rateOn(List<RateChange> changesInDateOrder, LocalDate sessionDate) {
        BigDecimal rate = changesInDateOrder.get(FIRST_CHANGE).oldRate();
        for (RateChange change : changesInDateOrder) {
            if (change.effectiveFrom().isAfter(sessionDate)) {
                return rate;
            }
            rate = change.newRate();
        }
        return rate;
    }
}