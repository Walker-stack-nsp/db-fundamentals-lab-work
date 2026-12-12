package seed;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * One version of a session, as written to session_history.
 */
public record SessionVersion(
        UUID sessionId,
        UUID tutorId,
        UUID subjectId,
        UUID hourlyRateId,
        String status,
        LocalDateTime startTime,
        LocalDateTime endTime,
        UUID createdBy,
        String reason) {
}