package seed;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.UUID;

import static seed.SeedStatements.insertReturningId;

public final class ReferenceDataWriter {

    private static final String SUBJECT_SEPARATOR = ";";
    private static final String INSERT_STAFF = "INSERT INTO staff (name) VALUES (?) RETURNING id";
    private static final String INSERT_TUTOR = "INSERT INTO tutor (name) VALUES (?) RETURNING id";
    private static final String INSERT_SUBJECT = "INSERT INTO subject (subject_name) VALUES (?) RETURNING id";
    private static final String INSERT_FAMILY =
            "INSERT INTO family (name, phone_number, email) VALUES (?, ?, ?) RETURNING id";
    private static final String INSERT_STUDENT = "INSERT INTO student (name, family_id) VALUES (?, ?) RETURNING id";
    private static final String INSERT_RATE =
            "INSERT INTO hourly_rate (amount, created_by) VALUES (?, ?) RETURNING id";

    public ReferenceIds write(Connection connection, SeedData seedData, String seedActor) throws SQLException {
        ReferenceIds ids = new ReferenceIds();
        writeStaff(connection, seedData, seedActor, ids);
        writeTutorsAndSubjects(connection, seedData, ids);
        writeFamiliesAndStudents(connection, seedData, ids);
        writeRates(connection, seedData, ids.staff(seedActor), ids);
        return ids;
    }

    private void writeStaff(Connection connection, SeedData seedData, String seedActor, ReferenceIds ids)
            throws SQLException {
        addStaffIfNew(connection, seedActor, ids);
        for (RateChange change : seedData.rateChanges()) {
            addStaffIfNew(connection, change.changedBy(), ids);
        }
    }

    private void writeTutorsAndSubjects(Connection connection, SeedData seedData, ReferenceIds ids)
            throws SQLException {
        for (CsvRecord tutor : seedData.tutors()) {
            addTutorIfNew(connection, tutor.get("tutor"), ids);
            for (String subject : tutor.get("subjects").split(SUBJECT_SEPARATOR)) {
                addSubjectIfNew(connection, subject.trim(), ids);
            }
        }
        for (SessionRow row : seedData.sessionRows()) {
            addTutorIfNew(connection, row.tutorName(), ids);
            addSubjectIfNew(connection, row.subjectName(), ids);
        }
    }

    private void writeFamiliesAndStudents(Connection connection, SeedData seedData, ReferenceIds ids)
            throws SQLException {
        for (SessionRow row : seedData.sessionRows()) {
            if (!ids.hasFamily(row.guardianEmail())) {
                ids.addFamily(row.guardianEmail(), insertReturningId(connection, INSERT_FAMILY,
                        row.guardianName(), row.guardianPhone(), row.guardianEmail()));
            }
            if (!ids.hasStudent(row.studentName())) {
                ids.addStudent(row.studentName(), insertReturningId(connection, INSERT_STUDENT,
                        row.studentName(), ids.family(row.guardianEmail())));
            }
        }
    }

    private void writeRates(Connection connection, SeedData seedData, UUID seedActorId, ReferenceIds ids)
            throws SQLException {
        for (BigDecimal amount : seedData.rateAmounts()) {
            if (!ids.hasRate(amount)) {
                ids.addRate(amount, insertReturningId(connection, INSERT_RATE, amount, seedActorId));
            }
        }
    }

    private void addStaffIfNew(Connection connection, String name, ReferenceIds ids) throws SQLException {
        if (!ids.hasStaff(name)) {
            ids.addStaff(name, insertReturningId(connection, INSERT_STAFF, name));
        }
    }

    private void addTutorIfNew(Connection connection, String name, ReferenceIds ids) throws SQLException {
        if (!ids.hasTutor(name)) {
            ids.addTutor(name, insertReturningId(connection, INSERT_TUTOR, name));
        }
    }

    private void addSubjectIfNew(Connection connection, String name, ReferenceIds ids) throws SQLException {
        if (!ids.hasSubject(name)) {
            ids.addSubject(name, insertReturningId(connection, INSERT_SUBJECT, name));
        }
    }
}
