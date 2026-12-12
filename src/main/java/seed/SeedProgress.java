package seed;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public final class SeedProgress {

    private final List<String> rejectedRows = new ArrayList<>();
    private final List<PendingNote> pendingNotes = new ArrayList<>();
    private int loadedSessions;

    public void recordLoaded(Optional<PendingNote> note) {
        loadedSessions++;
        note.ifPresent(pendingNotes::add);
    }

    public void recordRejected(String description) {
        rejectedRows.add(description);
    }

    public List<PendingNote> pendingNotes() {
        return List.copyOf(pendingNotes);
    }

    public SeedReport toReport(int writtenNotes) {
        return new SeedReport(false, loadedSessions, rejectedRows, writtenNotes);
    }
}
