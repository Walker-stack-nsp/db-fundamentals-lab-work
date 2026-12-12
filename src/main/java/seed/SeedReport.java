package seed;

import java.util.List;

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