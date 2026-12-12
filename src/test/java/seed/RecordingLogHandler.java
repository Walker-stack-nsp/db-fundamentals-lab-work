package seed;

import java.util.ArrayList;
import java.util.List;
import java.util.logging.Handler;
import java.util.logging.LogRecord;

public final class RecordingLogHandler extends Handler {

    private final List<LogRecord> records = new ArrayList<>();

    @Override
    public void publish(LogRecord logRecord) {
        records.add(logRecord);
    }

    @Override
    public void flush() {
        // Nothing is buffered: every record is kept the moment it is published.
    }

    @Override
    public void close() {
        // No resources to release.
    }

    public List<LogRecord> records() {
        return List.copyOf(records);
    }
}