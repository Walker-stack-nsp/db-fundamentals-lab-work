package seed;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.util.UUID;

public final class ReferenceDataWriter {

    private static final String SUBJECT_SEPARATOR = ";";

    public ReferenceIds write(SeedRepository repository, SeedData seedData, String seedActor) throws SQLException {
        ReferenceIds ids = new ReferenceIds();
        writeStaff(repository, seedData, seedActor, ids);
        writeTutorsAndSubjects(repository, seedData, ids);
        writeFamiliesAndStudents(repository, seedData, ids);
        writeRates(repository, seedData, ids.staff(seedActor), ids);
        return ids;
    }

    private void writeStaff(SeedRepository repository, SeedData seedData, String seedActor, ReferenceIds ids)
            throws SQLException {
        addStaffIfNew(repository, seedActor, ids);
        for (RateChange change : seedData.rateChanges()) {
            addStaffIfNew(repository, change.changedBy(), ids);
        }
    }

    private void writeTutorsAndSubjects(SeedRepository repository, SeedData seedData, ReferenceIds ids)
            throws SQLException {
        for (CsvRecord tutor : seedData.tutors()) {
            addTutorIfNew(repository, tutor.get("tutor"), ids);
            for (String subject : tutor.get("subjects").split(SUBJECT_SEPARATOR)) {
                addSubjectIfNew(repository, subject.trim(), ids);
            }
        }
        for (SessionRow row : seedData.sessionRows()) {
            addTutorIfNew(repository, row.tutorName(), ids);
            addSubjectIfNew(repository, row.subjectName(), ids);
        }
    }

    private void writeFamiliesAndStudents(SeedRepository repository, SeedData seedData, ReferenceIds ids)
            throws SQLException {
        for (SessionRow row : seedData.sessionRows()) {
            if (!ids.hasFamily(row.guardianEmail())) {
                ids.addFamily(row.guardianEmail(),
                        repository.insertFamily(row.guardianName(), row.guardianPhone(), row.guardianEmail()));
            }
            if (!ids.hasStudent(row.studentName())) {
                ids.addStudent(row.studentName(),
                        repository.insertStudent(row.studentName(), ids.family(row.guardianEmail())));
            }
        }
    }

    private void writeRates(SeedRepository repository, SeedData seedData, UUID seedActorId, ReferenceIds ids)
            throws SQLException {
        for (BigDecimal amount : seedData.rateAmounts()) {
            if (!ids.hasRate(amount)) {
                ids.addRate(amount, repository.insertRate(amount, seedActorId));
            }
        }
    }

    private void addStaffIfNew(SeedRepository repository, String name, ReferenceIds ids) throws SQLException {
        if (!ids.hasStaff(name)) {
            ids.addStaff(name, repository.insertStaff(name));
        }
    }

    private void addTutorIfNew(SeedRepository repository, String name, ReferenceIds ids) throws SQLException {
        if (!ids.hasTutor(name)) {
            ids.addTutor(name, repository.insertTutor(name));
        }
    }

    private void addSubjectIfNew(SeedRepository repository, String name, ReferenceIds ids) throws SQLException {
        if (!ids.hasSubject(name)) {
            ids.addSubject(name, repository.insertSubject(name));
        }
    }
}