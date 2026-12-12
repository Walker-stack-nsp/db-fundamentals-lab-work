package seed;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Joins each rescheduled row to the row it replaced, matching on student, subject and the time it was
 * moved from, so a session keeps one identity across reschedules.
 */
public final class RescheduleChainBuilder {

    private static final String RESCHEDULED = "RESCHEDULED";
    private static final String KEY_SEPARATOR = "|";

    public List<BookedSession> build(List<SessionRow> rows) {
        Map<Integer, List<SessionRow>> chainsByFirstRow = new LinkedHashMap<>();
        Map<String, List<SessionRow>> openChainsByMovedSlot = new HashMap<>();
        for (SessionRow row : sortedBySourceId(rows)) {
            List<SessionRow> chain = findChainFor(row, openChainsByMovedSlot);
            if (chain == null) {
                chain = new ArrayList<>();
                chainsByFirstRow.put(row.sourceId(), chain);
            }
            chain.add(row);
            if (RESCHEDULED.equals(row.status())) {
                openChainsByMovedSlot.put(slotKey(row), chain);
            }
        }
        return toBookedSessions(chainsByFirstRow);
    }

    private List<SessionRow> findChainFor(SessionRow row,
                                          Map<String, List<SessionRow>> openChainsByMovedSlot) {
        if (row.rescheduledFrom() == null) {
            return null;
        }
        String movedFrom = slotKey(row.studentName(), row.subjectName(), row.rescheduledFrom());
        List<SessionRow> chain = openChainsByMovedSlot.remove(movedFrom);
        if (chain == null) {
            throw new SeedDataException(row.describe() + " was rescheduled from a slot with no matching row");
        }
        return chain;
    }

    private String slotKey(SessionRow row) {
        return slotKey(row.studentName(), row.subjectName(), row.scheduledFor());
    }

    private String slotKey(String studentName, String subjectName, LocalDateTime time) {
        return studentName + KEY_SEPARATOR + subjectName + KEY_SEPARATOR + time;
    }

    private List<SessionRow> sortedBySourceId(List<SessionRow> rows) {
        List<SessionRow> sorted = new ArrayList<>(rows);
        sorted.sort(Comparator.comparingInt(SessionRow::sourceId));
        return sorted;
    }

    private List<BookedSession> toBookedSessions(Map<Integer, List<SessionRow>> chainsByFirstRow) {
        List<BookedSession> sessions = new ArrayList<>();
        for (List<SessionRow> chain : chainsByFirstRow.values()) {
            sessions.add(new BookedSession(chain));
        }
        return sessions;
    }
}
