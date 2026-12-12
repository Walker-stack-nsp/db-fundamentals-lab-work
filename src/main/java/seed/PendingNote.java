package seed;

/**
 * A note waiting to be written. Notes are written only after the database commit, so a load that is
 * rolled back never leaves note files behind.
 */
public record PendingNote(String folder, String studentName, String text) {
}
