package seed;

import java.math.BigDecimal;
import java.time.LocalDate;

public record RateChange(
        String studentName, BigDecimal oldRate, BigDecimal newRate, LocalDate effectiveFrom, String changedBy) {

    public static RateChange from(CsvRecord record) {
        return new RateChange(
                record.get("student_name"),
                new BigDecimal(record.get("old_rate_ghs")),
                new BigDecimal(record.get("new_rate_ghs")),
                LocalDate.parse(record.get("effective_from")),
                record.get("changed_by"));
    }
}
