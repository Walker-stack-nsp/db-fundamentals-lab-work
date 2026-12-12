package seed;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.logging.Logger;

public final class SeedProgress {

    private static final Logger LOGGER = Logger.getLogger(SeedProgress.class.getName());

    private final List<String> rejectedRows = new ArrayList<>();
    private final List<PendingNote> pendingNotes = new ArrayList<>();
    private int loadedSessions;

    public void recordLoaded(Optional<PendingNote> note) {
        loadedSessions++;
        note.ifPresent(pendingNotes::add);
    }

    // Logged the moment it happens, so a partial load can be traced to its source rows even if the
    // load later fails before its report is printed.
    public void recordRejected(String description) {
        rejectedRows.add(description);
        LOGGER.warning(() -> "Seed row rejected: " + description);
    }

    public List<PendingNote> pendingNotes() {
        return List.copyOf(pendingNotes);
    }

    public SeedReport toReport(int writtenNotes) {
        return new SeedReport(false, loadedSessions, rejectedRows, writtenNotes);
    }
}