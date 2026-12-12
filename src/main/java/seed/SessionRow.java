package seed;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * One row of sessions.csv. The rate column holds the student's current rate, not the rate on the
 * session date, so it is kept only as a fallback for students whose rate never changed.
 */
public record SessionRow(
        int sourceId,
        String studentName,
        String guardianName,
        String guardianPhone,
        String guardianEmail,
        String tutorName,
        String subjectName,
        LocalDateTime scheduledFor,
        int durationMinutes,
        String status,
        LocalDateTime rescheduledFrom,
        BigDecimal currentRate,
        String progressNote) {

    private static final DateTimeFormatter SOURCE_TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    public static SessionRow from(CsvRecord record) {
        return new SessionRow(
                Integer.parseInt(record.get("session_id")),
                record.get("student_name"),
                record.get("guardian_name"),
                record.get("guardian_phone"),
                record.get("guardian_email"),
                record.get("tutor"),
                record.get("subject"),
                LocalDateTime.parse(record.get("scheduled_for"), SOURCE_TIME_FORMAT),
                Integer.parseInt(record.get("duration_min")),
                record.get("status"),
                optionalTime(record, "rescheduled_from"),
                new BigDecimal(record.get("hourly_rate_ghs")),
                record.get("progress_notes"));
    }

    public boolean hasProgressNote() {
        return !progressNote.isEmpty();
    }

    public LocalDateTime endsAt() {
        return scheduledFor.plusMinutes(durationMinutes);
    }

    public String describe() {
        return "sessions.csv row " + sourceId + " (" + studentName + " with " + tutorName + ", "
                + scheduledFor.format(SOURCE_TIME_FORMAT) + ")";
    }

    private static LocalDateTime optionalTime(CsvRecord record, String column) {
        if (record.isBlank(column)) {
            return null;
        }
        return LocalDateTime.parse(record.get(column), SOURCE_TIME_FORMAT);
    }
}
