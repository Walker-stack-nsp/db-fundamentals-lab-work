package seed;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SeedProgressTest {

    private static final String REJECTED_ROW =
            "sessions.csv row 40 (Kojo Mensah with Mr Adjei, 2025-02-25 13:00) was rejected";

    private final Logger seedProgressLogger = Logger.getLogger(SeedProgress.class.getName());
    private final RecordingLogHandler logHandler = new RecordingLogHandler();

    @BeforeEach
    void listenToTheSeedLog() {
        seedProgressLogger.addHandler(logHandler);
    }

    @AfterEach
    void stopListening() {
        seedProgressLogger.removeHandler(logHandler);
    }

    @Test
    void logsEachRejectionWithItsSourceRowAsItHappens() {
        new SeedProgress().recordRejected(REJECTED_ROW);

        List<LogRecord> records = logHandler.records();
        assertEquals(1, records.size());
        assertEquals(Level.WARNING, records.get(0).getLevel());
        assertEquals("Seed row rejected: " + REJECTED_ROW, records.get(0).getMessage());
    }
}