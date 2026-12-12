package notes;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProgressNoteStoreTest {

    @TempDir
    Path notesRoot;

    @Test
    void namesTheFileAfterTheStudent() {
        assertEquals("kojo-mensah.txt", new ProgressNoteStore(notesRoot).fileNameFor("Kojo Mensah"));
    }

    @Test
    void neverLetsANameStepOutsideTheSessionFolder() {
        assertEquals("etc-passwd.txt", new ProgressNoteStore(notesRoot).fileNameFor("../../etc/passwd"));
    }

    @Test
    void writesTheNoteIntoTheSessionsFolder() throws IOException {
        ProgressNoteStore store = new ProgressNoteStore(notesRoot);
        String folder = store.folderFor(UUID.randomUUID());

        store.write(folder, "Abena Osei", "Needs more practice reading aloud.");

        Path note = Path.of(folder, "abena-osei.txt");
        assertTrue(note.startsWith(notesRoot));
        assertEquals("Needs more practice reading aloud.", Files.readString(note, StandardCharsets.UTF_8));
    }

    @Test
    void refusesAFolderOutsideTheNotesRoot() {
        ProgressNoteStore store = new ProgressNoteStore(notesRoot.resolve("progress-notes"));
        String escapingFolder = notesRoot.resolve("progress-notes/../elsewhere").toString();

        assertThrows(IllegalArgumentException.class, () -> store.write(escapingFolder, "Abena Osei", "Note"));
        assertFalse(Files.exists(notesRoot.resolve("elsewhere")));
    }

    @Test
    void neverOverwritesAnExistingNote() throws IOException {
        ProgressNoteStore store = new ProgressNoteStore(notesRoot);
        String folder = store.folderFor(UUID.randomUUID());
        store.write(folder, "Abena Osei", "First note");

        assertThrows(FileAlreadyExistsException.class, () -> store.write(folder, "Abena Osei", "Second note"));
    }
}