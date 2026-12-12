package demo;

import dao.DataAccessException;
import dao.FamilyDao;
import dao.JdbcExecutor;
import dao.StudentDao;
import db.ConnectionFactory;
import db.DatabaseConfig;
import db.DatabaseInitializer;
import model.Family;
import model.Student;

import java.time.LocalDate;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Runnable from plain Java: exercises create, read, update and delete for families and students against
 * the real database, shows the database refusing an unsafe delete, and leaves no demo rows behind.
 */
public final class DataAccessDemo {

    private static final Logger LOGGER = Logger.getLogger(DataAccessDemo.class.getName());
    private static final int FAILURE_EXIT_CODE = 1;
    private static final String SCHEMA_SCRIPT = "db/schema.sql";
    private static final String APPLICATION_SCHEMA = "public";
    private static final String INJECTION_ATTEMPT = "Robert'); DROP TABLE student;--";
    private static final int SHORT_ID_LENGTH = 8;

    private final FamilyDao familyDao;
    private final StudentDao studentDao;
    private final String runTag = UUID.randomUUID().toString().substring(0, SHORT_ID_LENGTH);

    private DataAccessDemo(JdbcExecutor executor) {
        this.familyDao = new FamilyDao(executor);
        this.studentDao = new StudentDao(executor);
    }

    // Any failure is logged with its cause and ends the demo with a failure exit code, so it never
    // stops without saying why.
    public static void main(String[] args) {
        try {
            ConnectionFactory connectionFactory =
                    new ConnectionFactory(DatabaseConfig.fromEnvironment(), APPLICATION_SCHEMA);
            new DatabaseInitializer(connectionFactory, SCHEMA_SCRIPT).initialize();
            new DataAccessDemo(new JdbcExecutor(connectionFactory)).run();
        } catch (RuntimeException failure) {
            LOGGER.log(Level.SEVERE, "Data-access demo stopped: " + failure.getMessage(), failure);
            System.exit(FAILURE_EXIT_CODE);
        }
    }

    private void run() {
        Family family = createFamily();
        Student student = createStudent(family);
        readBack(family, student);
        Family movedFamily = updateFamily(family);
        updateStudent(student);
        listStudentsOf(movedFamily);
        tryToDeleteFamilyWithStudents(movedFamily);
        deleteEverything(movedFamily, student);
        showInputIsNeverRunAsSql();
    }

    private Family createFamily() {
        Family family = familyDao.create(Family.unsaved(
                "Mrs Demo", "0240000000", "demo-" + runTag + "@example.com", "12 Liberation Road, Accra"));
        print("CREATE family", family);
        return family;
    }

    private Student createStudent(Family family) {
        Student student = studentDao.create(Student.unsaved(
                "Ama Demo", LocalDate.of(2014, 5, 3), "12 Liberation Road, Accra", family.id()));
        print("CREATE student", student);
        return student;
    }

    private void readBack(Family family, Student student) {
        print("READ family by id", familyDao.findById(family.id()).orElseThrow());
        print("READ student by id", studentDao.findById(student.id()).orElseThrow());
    }

    private Family updateFamily(Family family) {
        Family moved = new Family(family.id(), family.name(), "0550000000", family.email(), "4 Ring Road, Accra");
        print("UPDATE family phone and address, updated", familyDao.update(moved));
        print("READ family after update", familyDao.findById(family.id()).orElseThrow());
        return moved;
    }

    private void updateStudent(Student student) {
        Student moved = new Student(student.id(), student.name(), student.dateOfBirth(), "4 Ring Road, Accra",
                student.familyId());
        print("UPDATE student address, updated", studentDao.update(moved));
    }

    private void listStudentsOf(Family family) {
        print("READ students of the family", studentDao.findByFamily(family.id()));
    }

    private void tryToDeleteFamilyWithStudents(Family family) {
        try {
            familyDao.delete(family.id());
            print("DELETE family with a student", "unexpectedly allowed");
        } catch (DataAccessException refusal) {
            print("DELETE family with a student", "refused by the database, rule "
                    + refusal.violatedConstraint().orElse("(not named)"));
        }
    }

    private void deleteEverything(Family family, Student student) {
        print("DELETE student", studentDao.delete(student.id()));
        print("DELETE family, now that it has no students", familyDao.delete(family.id()));
        print("READ family after delete", familyDao.findById(family.id()));
    }

    private void showInputIsNeverRunAsSql() {
        Family family = familyDao.create(Family.unsaved(
                INJECTION_ATTEMPT, "0200000000", "injection-" + runTag + "@example.com", null));
        print("CREATE family named " + INJECTION_ATTEMPT, familyDao.findById(family.id()).orElseThrow().name());
        print("student table still answers, rows", studentDao.findAll().size());
        print("DELETE that family", familyDao.delete(family.id()));
    }

    private void print(String step, Object result) {
        System.out.println(step + ": " + result);
    }
}