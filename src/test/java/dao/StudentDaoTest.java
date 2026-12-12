package dao;

import db.TestDatabase;
import model.Family;
import model.Student;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static db.JdbcTestSupport.insertReturningId;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StudentDaoTest {

    private static final LocalDate KOJOS_BIRTHDAY = LocalDate.of(2013, 9, 14);

    private StudentDao studentDao;
    private UUID mensahFamily;
    private UUID quayeFamily;

    @BeforeEach
    void startWithTwoFamilies() throws SQLException {
        TestDatabase.resetSchema();
        TestDatabase.applySchema();
        JdbcExecutor executor = new JdbcExecutor(TestDatabase.connectionFactory());
        FamilyDao familyDao = new FamilyDao(executor);
        studentDao = new StudentDao(executor);
        mensahFamily = familyDao.create(
                Family.unsaved("Mr Mensah", "0201110002", "mensah.g@example.com", null)).id();
        quayeFamily = familyDao.create(
                Family.unsaved("Mrs Quaye", "0244880007", "quaye.g@example.com", null)).id();
    }

    @Test
    void createsAStudentInAFamily() {
        Student created = studentDao.create(kojo());

        assertNotNull(created.id());
        assertEquals(mensahFamily, created.familyId());
        assertEquals(KOJOS_BIRTHDAY, created.dateOfBirth());
    }

    @Test
    void keepsAnUnknownDateOfBirthEmpty() {
        Student created = studentDao.create(Student.unsaved("Esi Quaye", null, null, quayeFamily));

        assertNull(studentDao.findById(created.id()).orElseThrow().dateOfBirth());
    }

    @Test
    void readsAStudentBackById() {
        Student created = studentDao.create(kojo());

        assertEquals(Optional.of(created), studentDao.findById(created.id()));
    }

    @Test
    void listsTheStudentsOfOneFamily() {
        studentDao.create(kojo());
        studentDao.create(Student.unsaved("Esi Quaye", null, null, quayeFamily));

        List<String> names = studentDao.findByFamily(mensahFamily).stream().map(Student::name).toList();

        assertEquals(List.of("Kojo Mensah"), names);
    }

    @Test
    void updatesAStudent() {
        Student created = studentDao.create(kojo());
        Student moved = new Student(created.id(), created.name(), created.dateOfBirth(), "4 Ring Road",
                created.familyId());

        assertTrue(studentDao.update(moved));
        assertEquals(Optional.of(moved), studentDao.findById(created.id()));
    }

    @Test
    void reportsThatAnUnknownStudentWasNotUpdated() {
        Student unknown = new Student(UUID.randomUUID(), "Nobody", null, null, mensahFamily);

        assertFalse(studentDao.update(unknown));
    }

    @Test
    void refusesAStudentInAFamilyThatDoesNotExist() {
        Student orphan = Student.unsaved("Nobody", null, null, UUID.randomUUID());

        DataAccessException refusal = assertThrows(DataAccessException.class, () -> studentDao.create(orphan));

        assertEquals(Optional.of("fk_student_family"), refusal.violatedConstraint());
    }

    @Test
    void deletesAStudentWithNoAttendance() {
        Student created = studentDao.create(kojo());

        assertTrue(studentDao.delete(created.id()));
        assertEquals(Optional.empty(), studentDao.findById(created.id()));
    }

    @Test
    void refusesToDeleteAStudentWhoHasAttendance() throws SQLException {
        Student created = studentDao.create(kojo());
        addAttendance(created.id());

        DataAccessException refusal = assertThrows(DataAccessException.class, () -> studentDao.delete(created.id()));

        assertEquals(Optional.of("fk_attendance_records_student"), refusal.violatedConstraint());
    }

    @Test
    void reportsThatAnUnknownStudentWasNotDeleted() {
        assertFalse(studentDao.delete(UUID.randomUUID()));
    }

    private Student kojo() {
        return Student.unsaved("Kojo Mensah", KOJOS_BIRTHDAY, "7 Castle Road", mensahFamily);
    }

    private void addAttendance(UUID student) throws SQLException {
        try (Connection connection = TestDatabase.connectionFactory().openConnection()) {
            UUID session = insertReturningId(connection, "INSERT INTO session DEFAULT VALUES RETURNING id");
            insertReturningId(connection,
                    "INSERT INTO attendance_records (session_id, student_id) VALUES (?, ?) RETURNING id",
                    session, student);
        }
    }
}
