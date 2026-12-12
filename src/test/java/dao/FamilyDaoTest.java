package dao;

import db.TestDatabase;
import model.Family;
import model.Student;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FamilyDaoTest {

    private static final String INJECTION_ATTEMPT = "Robert'); DROP TABLE student;--";

    private FamilyDao familyDao;
    private StudentDao studentDao;

    @BeforeEach
    void startFromAnEmptySchema() throws SQLException {
        TestDatabase.resetSchema();
        TestDatabase.applySchema();
        JdbcExecutor executor = new JdbcExecutor(TestDatabase.connectionFactory());
        familyDao = new FamilyDao(executor);
        studentDao = new StudentDao(executor);
    }

    @Test
    void createsAFamilyWithAGeneratedId() {
        Family created = familyDao.create(osei());

        assertNotNull(created.id());
        assertEquals("Mrs Osei", created.name());
    }

    @Test
    void readsAFamilyBackById() {
        Family created = familyDao.create(osei());

        assertEquals(Optional.of(created), familyDao.findById(created.id()));
    }

    @Test
    void findsNothingForAnUnknownId() {
        assertEquals(Optional.empty(), familyDao.findById(UUID.randomUUID()));
    }

    @Test
    void listsEveryFamilyByName() {
        familyDao.create(Family.unsaved("Mrs Quaye", "0244880007", "quaye.g@example.com", null));
        familyDao.create(osei());

        List<String> names = familyDao.findAll().stream().map(Family::name).toList();

        assertEquals(List.of("Mrs Osei", "Mrs Quaye"), names);
    }

    @Test
    void updatesAFamily() {
        Family created = familyDao.create(osei());
        Family moved = new Family(created.id(), created.name(), "0550000000", created.email(), "4 Ring Road");

        assertTrue(familyDao.update(moved));
        assertEquals(Optional.of(moved), familyDao.findById(created.id()));
    }

    @Test
    void reportsThatAnUnknownFamilyWasNotUpdated() {
        Family unknown = new Family(UUID.randomUUID(), "Nobody", "0200000000", null, null);

        assertFalse(familyDao.update(unknown));
    }

    @Test
    void deletesAFamilyWithNoStudents() {
        Family created = familyDao.create(osei());

        assertTrue(familyDao.delete(created.id()));
        assertEquals(Optional.empty(), familyDao.findById(created.id()));
    }

    @Test
    void refusesToDeleteAFamilyThatStillHasStudents() {
        Family created = familyDao.create(osei());
        studentDao.create(Student.unsaved("Abena Osei", null, null, created.id()));

        DataAccessException refusal = assertThrows(DataAccessException.class, () -> familyDao.delete(created.id()));

        assertEquals(Optional.of("fk_student_family"), refusal.violatedConstraint());
    }

    @Test
    void keepsRawDatabaseTextOutOfTheRefusalMessage() {
        Family created = familyDao.create(osei());
        studentDao.create(Student.unsaved("Abena Osei", null, null, created.id()));

        DataAccessException refusal = assertThrows(DataAccessException.class, () -> familyDao.delete(created.id()));

        assertEquals("Update failed: refused by rule fk_student_family", refusal.getMessage());
    }

    @Test
    void storesInputAsDataAndNeverRunsItAsSql() {
        Family created = familyDao.create(Family.unsaved(INJECTION_ATTEMPT, "0200000000", null, null));

        assertEquals(INJECTION_ATTEMPT, familyDao.findById(created.id()).orElseThrow().name());
        assertTrue(studentDao.findAll().isEmpty());
    }

    private Family osei() {
        return Family.unsaved("Mrs Osei", "0209990003", "osei.g@example.com", "12 Liberation Road");
    }
}