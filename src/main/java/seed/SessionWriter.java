package seed;

import notes.ProgressNoteStore;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static seed.SeedStatements.execute;
import static seed.SeedStatements.insertReturningId;

/**
 * Writes one session with its full history: a PENDING version for each time it was booked, then a
 * version for its outcome, then the student's attendance and, when billable, the bill.
 */
public final class SessionWriter {

    private static final String PENDING = "PENDING";
    private static final String RESCHEDULED_FROM = "Rescheduled from ";
    private static final DateTimeFormatter REASON_TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private static final String INSERT_SESSION = "INSERT INTO session (id, note_path) VALUES (?, ?) RETURNING id";
    private static final String INSERT_VERSION =
            "INSERT INTO session_history (session_id, tutor_id, subject_id, hourly_rate_id, status,"
                    + " start_time, end_time, created_by, reason)"
                    + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?) RETURNING id";
    private static final String RETIRE_CURRENT_VERSION =
            "UPDATE session_history SET is_current = FALSE WHERE session_id = ? AND is_current";
    private static final String INSERT_ATTENDANCE =
            "INSERT INTO attendance_records (session_id, student_id, is_present) VALUES (?, ?, ?) RETURNING id";
    private static final String INSERT_BILL =
            "INSERT INTO billing (session_id, student_id) VALUES (?, ?) RETURNING id";

    private final RateResolver rateResolver;
    private final ReferenceIds ids;
    private final UUID seedActorId;
    private final ProgressNoteStore noteStore;

    public SessionWriter(RateResolver rateResolver, ReferenceIds ids, UUID seedActorId, ProgressNoteStore noteStore) {
        this.rateResolver = rateResolver;
        this.ids = ids;
        this.seedActorId = seedActorId;
        this.noteStore = noteStore;
    }

    public Optional<PendingNote> write(Connection connection, BookedSession booked) throws SQLException {
        SessionRow finalRow = booked.finalRow();
        // The id is chosen here so the notes folder, which is named after it, is known before the insert.
        UUID sessionId = UUID.randomUUID();
        Optional<PendingNote> note = noteFor(sessionId, finalRow);
        insertReturningId(connection, INSERT_SESSION, sessionId, note.map(PendingNote::folder).orElse(null));
        writeBookings(connection, sessionId, booked.rows());
        SessionOutcome outcome = SessionOutcome.fromSourceStatus(finalRow.status());
        addVersion(connection, sessionId, finalRow, outcome.sessionStatus(), outcome.reason());
        UUID studentId = ids.student(finalRow.studentName());
        insertReturningId(connection, INSERT_ATTENDANCE, sessionId, studentId, outcome.present());
        if (outcome.billable()) {
            insertReturningId(connection, INSERT_BILL, sessionId, studentId);
        }
        return note;
    }

    private Optional<PendingNote> noteFor(UUID sessionId, SessionRow row) {
        if (!row.hasProgressNote()) {
            return Optional.empty();
        }
        return Optional.of(new PendingNote(noteStore.folderFor(sessionId), row.studentName(), row.progressNote()));
    }

    private void writeBookings(Connection connection, UUID sessionId, List<SessionRow> rows) throws SQLException {
        insertVersion(connection, sessionId, rows.get(0), PENDING, null);
        for (int index = 1; index < rows.size(); index++) {
            String reason = RESCHEDULED_FROM + rows.get(index - 1).scheduledFor().format(REASON_TIME_FORMAT);
            addVersion(connection, sessionId, rows.get(index), PENDING, reason);
        }
    }

    // The current version is retired before its replacement is added, so the session never holds
    // two slots at once.
    private void addVersion(Connection connection, UUID sessionId, SessionRow row, String status, String reason)
            throws SQLException {
        execute(connection, RETIRE_CURRENT_VERSION, sessionId);
        insertVersion(connection, sessionId, row, status, reason);
    }

    private void insertVersion(Connection connection, UUID sessionId, SessionRow row, String status, String reason)
            throws SQLException {
        insertReturningId(connection, INSERT_VERSION,
                sessionId,
                ids.tutor(row.tutorName()),
                ids.subject(row.subjectName()),
                ids.rate(rateResolver.rateFor(row)),
                status,
                row.scheduledFor(),
                row.endsAt(),
                seedActorId,
                reason);
    }
}
