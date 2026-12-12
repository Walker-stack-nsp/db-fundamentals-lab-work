package seed;

import db.TestDatabase;
import notes.ProgressNoteStore;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Evidence that the export loads as the ambiguity log describes, and that the database itself
 * refuses the double booking hidden in it.
 */
class SeedLoaderTest {

    private static final int SESSIONS_IN_EXPORT = 39;
    private static final int REJECTED_DOUBLE_BOOKINGS = 1;
    private static final String REJECTED_ROW = "sessions.csv row 40 (Kojo Mensah with Mr Adjei, 2025-02-25 13:00)";
    // 21 rows carry a note; row 40 is the rejected double booking, so its note is not written.
    private static final int NOTES_WRITTEN = 20;
    private static final String KOJOS_NOTE_FILE = "kojo-mensah.txt";
    // Kojo has notes on rows 9, 24, 29 and 40; row 40 is rejected.
    private static final long KOJOS_NOTES_OUTSIDE_THE_REJECTED_ROW = 3;

    @TempDir
    Path notesRoot;

    private Connection connection;
    private SeedReport report;

    @BeforeEach
    void loadTheSeedIntoAFreshSchema() throws SQLException {
        TestDatabase.resetSchema();
        TestDatabase.applySchema();
        report = newLoader().load();
        connection = TestDatabase.connectionFactory().openConnection();
    }

    @AfterEach
    void closeConnection() throws SQLException {
        // Null when setup failed before connecting; the setup failure is the error worth reporting.
        if (connection != null) {
            connection.close();
        }
    }

    @Test
    void loadsEverySessionExceptTheDoubleBooking() throws SQLException {
        assertEquals(SESSIONS_IN_EXPORT - REJECTED_DOUBLE_BOOKINGS, report.loadedSessions());
        assertEquals(report.loadedSessions(), count("SELECT count(*) FROM session"));
    }

    @Test
    void reportsTheRejectedDoubleBooking() {
        assertEquals(REJECTED_DOUBLE_BOOKINGS, report.rejectedRows().size());
        assertTrue(report.rejectedRows().get(0).startsWith(REJECTED_ROW), report.rejectedRows().get(0));
    }

    @Test
    void keepsAdwoaInTheContestedSlot() throws SQLException {
        List<String> students = strings(
                "SELECT st.name FROM session_history h"
                        + " JOIN attendance_records a ON a.session_id = h.session_id"
                        + " JOIN student st ON st.id = a.student_id"
                        + " JOIN tutor t ON t.id = h.tutor_id"
                        + " WHERE h.is_current AND t.name = 'Mr Adjei' AND h.start_time = '2025-02-25 13:00'");

        assertEquals(List.of("Adwoa Frimpong"), students);
    }

    @Test
    void keepsAbenasReschedulesAsOneSessionWithItsFullHistory() throws SQLException {
        List<String> versions = strings(
                "SELECT h.status || ' ' || to_char(h.start_time, 'YYYY-MM-DD HH24:MI') || ' at ' || r.amount"
                        + " FROM session_history h JOIN hourly_rate r ON r.id = h.hourly_rate_id"
                        + " WHERE h.session_id = (SELECT session_id FROM session_history"
                        + "   WHERE start_time = '2025-02-12 18:00')"
                        + " ORDER BY h.created_at");

        assertEquals(List.of(
                "PENDING 2025-02-12 18:00 at 50.00",
                "PENDING 2025-02-13 18:00 at 50.00",
                "PENDING 2025-02-19 18:00 at 60.00",
                "COMPLETED 2025-02-19 18:00 at 60.00"), versions);
    }

    @Test
    void chargesTheRateInForceOnEachSessionDate() throws SQLException {
        List<String> kojosRates = strings(
                "SELECT to_char(h.start_time, 'MM-DD') || ' ' || r.amount FROM session_history h"
                        + " JOIN hourly_rate r ON r.id = h.hourly_rate_id"
                        + " JOIN attendance_records a ON a.session_id = h.session_id"
                        + " JOIN student st ON st.id = a.student_id"
                        + " WHERE h.is_current AND st.name = 'Kojo Mensah' ORDER BY h.start_time");

        assertEquals(List.of("02-04 60.00", "02-06 60.00", "02-20 70.00", "02-20 70.00", "02-25 70.00",
                "02-27 70.00"), kojosRates);
    }

    @Test
    void recordsNoShowsAsCompletedWithTheStudentAbsentAndBilled() throws SQLException {
        long billedNoShows = count("SELECT count(*) FROM attendance_records a"
                + " JOIN session_history h ON h.session_id = a.session_id AND h.is_current"
                + " JOIN billing b ON b.session_id = a.session_id AND b.student_id = a.student_id"
                + " WHERE a.is_present = FALSE AND h.status = 'COMPLETED'");

        assertEquals(4, billedNoShows);
    }

    @Test
    void leavesCancelledSessionsUnbilledWithAttendanceUnknown() throws SQLException {
        long unbilledUnknownCancellations = count("SELECT count(*) FROM session_history h"
                + " JOIN attendance_records a ON a.session_id = h.session_id"
                + " LEFT JOIN billing b ON b.session_id = h.session_id"
                + " WHERE h.is_current AND h.status = 'CANCELLED' AND a.is_present IS NULL AND b.id IS NULL"
                + " AND h.reason IS NOT NULL");

        assertEquals(2, unbilledUnknownCancellations);
    }

    @Test
    void billsEveryCompletedSessionOnce() throws SQLException {
        assertEquals(36, count("SELECT count(*) FROM billing"));
    }

    @Test
    void treatsGuardianEmailsCaseInsensitively() throws SQLException {
        assertEquals(7, count("SELECT count(*) FROM family"));
        assertEquals(7, count("SELECT count(*) FROM student"));
    }

    @Test
    void recordsWhoCreatedEachRate() throws SQLException {
        assertEquals(4, count("SELECT count(*) FROM audit_log a JOIN staff s ON s.id = a.staff_id"
                + " WHERE a.action = 'CREATE' AND s.name = 'Centre manager'"));
    }

    @Test
    void loadsOnlyOnce() throws SQLException {
        SeedReport secondLoad = newLoader().load();

        assertTrue(secondLoad.skipped());
        assertEquals(report.loadedSessions(), count("SELECT count(*) FROM session"));
    }

    @Test
    void writesEachProgressNoteIntoItsSessionFolder() throws SQLException, IOException {
        assertEquals(NOTES_WRITTEN, report.writtenNotes());
        assertEquals(NOTES_WRITTEN, count("SELECT count(*) FROM session WHERE note_path IS NOT NULL"));
        assertEquals(NOTES_WRITTEN, noteFiles().size());
    }

    @Test
    void keepsCommasInsideQuotedNotes() throws SQLException, IOException {
        String selormsFolder = strings("SELECT s.note_path FROM session s"
                + " JOIN session_history h ON h.session_id = s.id AND h.is_current"
                + " WHERE h.start_time = '2025-02-12 15:00'").get(0);

        String note = Files.readString(Path.of(selormsFolder, "selorm-agbeko.txt"), StandardCharsets.UTF_8);

        assertEquals("Excellent progress, ahead of the class.", note);
    }

    @Test
    void writesNoNoteForTheRejectedSession() throws IOException {
        long kojosNoteFiles = noteFiles().stream()
                .filter(file -> file.getFileName().toString().equals(KOJOS_NOTE_FILE))
                .count();

        assertEquals(KOJOS_NOTES_OUTSIDE_THE_REJECTED_ROW, kojosNoteFiles);
    }

    private SeedLoader newLoader() {
        return new SeedLoader(TestDatabase.connectionFactory(), new ProgressNoteStore(notesRoot));
    }

    private List<Path> noteFiles() throws IOException {
        try (Stream<Path> files = Files.walk(notesRoot)) {
            return files.filter(Files::isRegularFile).toList();
        }
    }

    private long count(String sql) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet rows = statement.executeQuery()) {
            if (!rows.next()) {
                throw new IllegalStateException("Count returned no row: " + sql);
            }
            return rows.getLong(1);
        }
    }

    private List<String> strings(String sql) throws SQLException {
        List<String> values = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet rows = statement.executeQuery()) {
            while (rows.next()) {
                values.add(rows.getString(1));
            }
        }
        return values;
    }
}
