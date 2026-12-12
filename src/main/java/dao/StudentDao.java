package dao;

import model.Student;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public final class StudentDao {

    private static final String COLUMNS = "id, name, dob, residential_address, family_id";
    private static final String INSERT =
            "INSERT INTO student (name, dob, residential_address, family_id) VALUES (?, ?, ?, ?)"
                    + " RETURNING " + COLUMNS;
    private static final String SELECT_BY_ID = "SELECT " + COLUMNS + " FROM student WHERE id = ?";
    private static final String SELECT_ALL = "SELECT " + COLUMNS + " FROM student ORDER BY name, id";
    private static final String SELECT_BY_FAMILY =
            "SELECT " + COLUMNS + " FROM student WHERE family_id = ? ORDER BY name, id";
    private static final String UPDATE =
            "UPDATE student SET name = ?, dob = ?, residential_address = ?, family_id = ? WHERE id = ?";
    private static final String DELETE = "DELETE FROM student WHERE id = ?";
    private static final int ONE_ROW = 1;

    private final JdbcExecutor executor;

    public StudentDao(JdbcExecutor executor) {
        this.executor = executor;
    }

    public Student create(Student student) {
        return executor.insertReturning(INSERT, this::toStudent,
                student.name(), student.dateOfBirth(), student.residentialAddress(), student.familyId());
    }

    public Optional<Student> findById(UUID id) {
        return executor.queryForOptional(SELECT_BY_ID, this::toStudent, id);
    }

    public List<Student> findAll() {
        return executor.queryForList(SELECT_ALL, this::toStudent);
    }

    public List<Student> findByFamily(UUID familyId) {
        return executor.queryForList(SELECT_BY_FAMILY, this::toStudent, familyId);
    }

    /**
     * Returns false when no student has the given id, so a caller can tell "nothing to update" apart from success.
     */
    public boolean update(Student student) {
        int updatedRows = executor.update(UPDATE, student.name(), student.dateOfBirth(),
                student.residentialAddress(), student.familyId(), student.id());
        return updatedRows == ONE_ROW;
    }

    /**
     * Returns false when no student has the given id. Throws DataAccessException, naming
     * fk_attendance_records_student, when the student has attendance: it is evidence for bills and reports.
     */
    public boolean delete(UUID id) {
        return executor.update(DELETE, id) == ONE_ROW;
    }

    private Student toStudent(ResultSet row) throws SQLException {
        return new Student(
                row.getObject("id", UUID.class),
                row.getString("name"),
                row.getObject("dob", LocalDate.class),
                row.getString("residential_address"),
                row.getObject("family_id", UUID.class));
    }
}
