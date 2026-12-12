package seed;

import java.util.List;

public record SeedReport(boolean skipped, int loadedSessions, List<String> rejectedRows, int writtenNotes) {

    private static final int NONE = 0;

    public SeedReport {
        rejectedRows = List.copyOf(rejectedRows);
    }

    public static SeedReport skippedBecauseDataExists() {
        return new SeedReport(true, NONE, List.of(), NONE);
    }
}
