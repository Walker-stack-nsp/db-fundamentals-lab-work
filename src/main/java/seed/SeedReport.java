package seed;

import java.util.List;

/**
 * What one seed load did, as printed by BrightPath.
 *
 * @param skipped        true when nothing was loaded because the database already held sessions
 * @param loadedSessions sessions written, counting a rescheduled session once
 * @param rejectedRows   one line per export row the database refused, naming the row and why
 * @param writtenNotes   progress note files written after the load was committed
 */
public record SeedReport(boolean skipped, int loadedSessions, List<String> rejectedRows, int writtenNotes) {

    private static final int NO_SESSIONS_LOADED = 0;
    private static final int NO_NOTES_WRITTEN = 0;

    public SeedReport {
        rejectedRows = List.copyOf(rejectedRows);
    }

    public static SeedReport skippedBecauseDataExists() {
        return new SeedReport(true, NO_SESSIONS_LOADED, List.of(), NO_NOTES_WRITTEN);
    }
}