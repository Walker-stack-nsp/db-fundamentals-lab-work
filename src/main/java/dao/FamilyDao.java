package dao;

import model.Family;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public final class FamilyDao {

    private static final String COLUMNS = "id, name, phone_number, email, residential_address";
    private static final String INSERT =
            "INSERT INTO family (name, phone_number, email, residential_address) VALUES (?, ?, ?, ?)"
                    + " RETURNING " + COLUMNS;
    private static final String SELECT_BY_ID = "SELECT " + COLUMNS + " FROM family WHERE id = ?";
    private static final String SELECT_ALL = "SELECT " + COLUMNS + " FROM family ORDER BY name, id";
    private static final String UPDATE =
            "UPDATE family SET name = ?, phone_number = ?, email = ?, residential_address = ? WHERE id = ?";
    private static final String DELETE = "DELETE FROM family WHERE id = ?";
    private static final int ONE_ROW = 1;

    private final JdbcExecutor executor;

    public FamilyDao(JdbcExecutor executor) {
        this.executor = executor;
    }

    public Family create(Family family) {
        return executor.insertReturning(INSERT, this::toFamily,
                family.name(), family.phoneNumber(), family.email(), family.residentialAddress());
    }

    public Optional<Family> findById(UUID id) {
        return executor.queryForOptional(SELECT_BY_ID, this::toFamily, id);
    }

    public List<Family> findAll() {
        return executor.queryForList(SELECT_ALL, this::toFamily);
    }

    /**
     * Returns false when no family has the given id, so a caller can tell "nothing to update" apart from success.
     */
    public boolean update(Family family) {
        int updatedRows = executor.update(UPDATE,
                family.name(), family.phoneNumber(), family.email(), family.residentialAddress(), family.id());
        return updatedRows == ONE_ROW;
    }

    /**
     * Returns false when no family has the given id. Throws DataAccessException, naming fk_student_family,
     * when the family still has students: billing reaches the family through them, so the database refuses.
     */
    public boolean delete(UUID id) {
        return executor.update(DELETE, id) == ONE_ROW;
    }

    private Family toFamily(ResultSet row) throws SQLException {
        return new Family(
                row.getObject("id", UUID.class),
                row.getString("name"),
                row.getString("phone_number"),
                row.getString("email"),
                row.getString("residential_address"));
    }
}
