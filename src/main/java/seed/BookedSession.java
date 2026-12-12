package seed;

import java.util.List;

/**
 * One session as the centre sees it. The export writes a reschedule as a new row, so one session can
 * span several rows; the last row holds the final time and outcome (ambiguity log, item 9).
 */
public record BookedSession(List<SessionRow> rows) {

    public BookedSession {
        rows = List.copyOf(rows);
    }

    public SessionRow finalRow() {
        return rows.get(rows.size() - 1);
    }

    public String describe() {
        return finalRow().describe();
    }
}
