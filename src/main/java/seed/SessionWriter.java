package seed;

import notes.ProgressNoteStore;

import java.sql.SQLException;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Writes one session with its full history: a PENDING version for each time it was booked, then a
 * version for its outcome, then the student's attendance and, when billable, the bill.
 */
public final class SessionWriter {

    private static final String PENDING = "PENDING";
    private static final String RESCHEDULED_FROM = "Rescheduled from ";
    private static final DateTimeFormatter REASON_TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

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

    public Optional<PendingNote> write(SeedRepository repository, BookedSession booked) throws SQLException {
        SessionRow finalRow = booked.finalRow();
        // The id is chosen here so the notes folder, which is named after it, is known before the insert.
        UUID sessionId = UUID.randomUUID();
        Optional<PendingNote> note = noteFor(sessionId, finalRow);
        repository.insertSession(sessionId, note.map(PendingNote::folder).orElse(null));
        writeBookings(repository, sessionId, booked.rows());
        SessionOutcome outcome = SessionOutcome.fromSourceStatus(finalRow.status());
        addVersion(repository, versionOf(sessionId, finalRow, outcome.sessionStatus(), outcome.reason()));
        UUID studentId = ids.student(finalRow.studentName());
        repository.insertAttendance(sessionId, studentId, outcome.present());
        if (outcome.billable()) {
            repository.insertBill(sessionId, studentId);
        }
        return note;
    }

    private Optional<PendingNote> noteFor(UUID sessionId, SessionRow row) {
        if (!row.hasProgressNote()) {
            return Optional.empty();
        }
        return Optional.of(new PendingNote(noteStore.folderFor(sessionId), row.studentName(), row.progressNote()));
    }

    private void writeBookings(SeedRepository repository, UUID sessionId, List<SessionRow> rows) throws SQLException {
        repository.insertVersion(versionOf(sessionId, rows.get(0), PENDING, null));
        for (int index = 1; index < rows.size(); index++) {
            String reason = RESCHEDULED_FROM + rows.get(index - 1).scheduledFor().format(REASON_TIME_FORMAT);
            addVersion(repository, versionOf(sessionId, rows.get(index), PENDING, reason));
        }
    }

    // The current version is retired before its replacement is added, so the session never holds
    // two slots at once.
    private void addVersion(SeedRepository repository, SessionVersion version) throws SQLException {
        repository.retireCurrentVersion(version.sessionId());
        repository.insertVersion(version);
    }

    private SessionVersion versionOf(UUID sessionId, SessionRow row, String status, String reason) {
        return new SessionVersion(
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