package notes;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Locale;
import java.util.UUID;

/**
 * Progress notes live as files outside the database, one folder per session, and the session row stores
 * that folder (ambiguity log, items 18 and 19). The lab writes plain text; production could write PDFs
 * into the same folders without any change to the schema. The recommendation and the alternatives
 * considered are in DESIGN_RATIONALE.md, section 5.
 */
public final class ProgressNoteStore {

    private static final String NOTE_EXTENSION = ".txt";
    private static final String NOT_SAFE_IN_FILE_NAMES = "[^a-z0-9]+";
    private static final String WORD_SEPARATOR = "-";
    private static final String UNNAMED_STUDENT = "student";
    private static final char STORED_SEPARATOR = '/';

    private final Path root;
    private final Path absoluteRoot;

    public ProgressNoteStore(Path root) {
        this.root = root;
        this.absoluteRoot = root.toAbsolutePath().normalize();
    }

    // Stored with forward slashes so the same path works on Windows, macOS and Linux.
    public String folderFor(UUID sessionId) {
        return root.resolve(sessionId.toString()).toString().replace(File.separatorChar, STORED_SEPARATOR);
    }

    // CREATE_NEW: a note that already exists is never silently overwritten.
    public void write(String folder, String studentName, String noteText) throws IOException {
        Path sessionFolder = requireInsideRoot(folder);
        Files.createDirectories(sessionFolder);
        Files.writeString(sessionFolder.resolve(fileNameFor(studentName)), noteText, StandardCharsets.UTF_8,
                StandardOpenOption.CREATE_NEW);
    }

    // The folder arrives as a string that has been stored in the database, so it is checked again here:
    // a changed note_path such as "progress-notes/../../etc" must never let a note be written outside
    // the notes root.
    private Path requireInsideRoot(String folder) {
        Path sessionFolder = Path.of(folder).toAbsolutePath().normalize();
        if (!sessionFolder.startsWith(absoluteRoot)) {
            throw new IllegalArgumentException("Note folder is outside the progress notes folder: " + folder);
        }
        return sessionFolder;
    }

    // The file name comes from data, so anything that could step outside the session folder, such as
    // "../", is reduced to letters, digits and hyphens.
    public String fileNameFor(String studentName) {
        String safeName = studentName.toLowerCase(Locale.ROOT)
                .replaceAll(NOT_SAFE_IN_FILE_NAMES, WORD_SEPARATOR)
                .replaceAll("^-+|-+$", "");
        if (safeName.isEmpty()) {
            return UNNAMED_STUDENT + NOTE_EXTENSION;
        }
        return safeName + NOTE_EXTENSION;
    }
}