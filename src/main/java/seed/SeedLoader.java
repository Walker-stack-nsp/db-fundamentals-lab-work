package seed;

import db.ConnectionFactory;
import notes.ProgressNoteStore;

import java.io.IOException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Savepoint;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

/**
 * Loads the centre's exported data once, into an empty database, in one transaction. A session the
 * schema refuses, such as a tutor double-booking, is recorded as rejected and the rest still load;
 * any other failure keeps nothing.
 */
public final class SeedLoader {

    private static final String SESSIONS_FILE = "seed/sessions.csv";
    private static final String TUTORS_FILE = "seed/tutors.csv";
    private static final String RATE_CHANGES_FILE = "seed/rate_changes.csv";
    // The manager's log names this staff member, so the seed's changes are credited to them.
    private static final String SEED_ACTOR = "Centre manager";
    private static final String TUTOR_ALREADY_BOOKED = "23P01";
    private static final String ANY_SESSION = "SELECT EXISTS (SELECT 1 FROM session)";

    private final ConnectionFactory connectionFactory;
    private final ProgressNoteStore noteStore;
    private final CsvReader csvReader = new CsvReader();
    private final RescheduleChainBuilder chainBuilder = new RescheduleChainBuilder();
    private final ReferenceDataWriter referenceDataWriter = new ReferenceDataWriter();

    public SeedLoader(ConnectionFactory connectionFactory, ProgressNoteStore noteStore) {
        this.connectionFactory = connectionFactory;
        this.noteStore = noteStore;
    }

    public SeedReport load() {
        SeedData seedData = readSeedData();
        try (Connection connection = connectionFactory.openConnection()) {
            if (alreadySeeded(connection)) {
                return SeedReport.skippedBecauseDataExists();
            }
            return loadInTransaction(connection, seedData);
        } catch (SQLException exception) {
            throw new SeedDataException("Seed load failed; nothing was kept", exception);
        }
    }

    private SeedData readSeedData() {
        return new SeedData(
                readRows(SESSIONS_FILE, SessionRow::from),
                csvReader.read(TUTORS_FILE),
                readRows(RATE_CHANGES_FILE, RateChange::from));
    }

    private <T> List<T> readRows(String file, Function<CsvRecord, T> mapper) {
        List<T> rows = new ArrayList<>();
        for (CsvRecord record : csvReader.read(file)) {
            rows.add(mapper.apply(record));
        }
        return rows;
    }

    private boolean alreadySeeded(Connection connection) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(ANY_SESSION);
             ResultSet rows = statement.executeQuery()) {
            return rows.next() && rows.getBoolean(1);
        }
    }

    private SeedReport loadInTransaction(Connection connection, SeedData seedData) throws SQLException {
        connection.setAutoCommit(false);
        SeedProgress progress;
        try {
            progress = writeEverything(connection, seedData);
            connection.commit();
        } catch (SQLException | RuntimeException exception) {
            rollback(connection, exception);
            throw exception;
        }
        return progress.toReport(writeNotes(progress.pendingNotes()));
    }

    private SeedProgress writeEverything(Connection connection, SeedData seedData) throws SQLException {
        ReferenceIds ids = referenceDataWriter.write(connection, seedData, SEED_ACTOR);
        SessionWriter sessionWriter = new SessionWriter(
                new RateResolver(seedData.rateChanges()), ids, ids.staff(SEED_ACTOR), noteStore);
        SeedProgress progress = new SeedProgress();
        for (BookedSession booked : chainBuilder.build(seedData.sessionRows())) {
            writeOrReject(connection, sessionWriter, booked, progress);
        }
        return progress;
    }

    // A savepoint lets one refused session be undone without losing the sessions already written.
    private void writeOrReject(Connection connection, SessionWriter sessionWriter, BookedSession booked,
                               SeedProgress progress) throws SQLException {
        Savepoint beforeSession = connection.setSavepoint();
        try {
            Optional<PendingNote> note = sessionWriter.write(connection, booked);
            connection.releaseSavepoint(beforeSession);
            progress.recordLoaded(note);
        } catch (SQLException exception) {
            if (!TUTOR_ALREADY_BOOKED.equals(exception.getSQLState())) {
                throw exception;
            }
            connection.rollback(beforeSession);
            progress.recordRejected(booked.describe() + " was rejected: the tutor is already booked for that time");
        }
    }

    // Runs after the commit, so a rolled-back load never leaves note files behind. If writing fails, the
    // database rows stay and the error says so plainly.
    private int writeNotes(List<PendingNote> pendingNotes) {
        try {
            for (PendingNote note : pendingNotes) {
                noteStore.write(note.folder(), note.studentName(), note.text());
            }
            return pendingNotes.size();
        } catch (IOException exception) {
            throw new SeedDataException(
                    "Seed rows were saved, but the progress notes could not all be written", exception);
        }
    }

    private void rollback(Connection connection, Exception cause) {
        try {
            connection.rollback();
        } catch (SQLException rollbackFailure) {
            cause.addSuppressed(rollbackFailure);
        }
    }
}
