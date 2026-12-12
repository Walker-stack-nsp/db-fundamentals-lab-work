package seed;

import java.math.BigDecimal;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public record SeedData(List<SessionRow> sessionRows, List<CsvRecord> tutors, List<RateChange> rateChanges) {

    public SeedData {
        sessionRows = List.copyOf(sessionRows);
        tutors = List.copyOf(tutors);
        rateChanges = List.copyOf(rateChanges);
    }

    public Set<BigDecimal> rateAmounts() {
        Set<BigDecimal> amounts = new LinkedHashSet<>();
        for (SessionRow row : sessionRows) {
            amounts.add(row.currentRate());
        }
        for (RateChange change : rateChanges) {
            amounts.add(change.oldRate());
            amounts.add(change.newRate());
        }
        return amounts;
    }
}
