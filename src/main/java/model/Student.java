package model;

import java.time.LocalDate;
import java.util.UUID;

/**
 * A student as stored. The id is null until the student has been saved, because the database generates it.
 */
public record Student(UUID id, String name, LocalDate dateOfBirth, String residentialAddress, UUID familyId) {

    public static Student unsaved(String name, LocalDate dateOfBirth, String residentialAddress, UUID familyId) {
        return new Student(null, name, dateOfBirth, residentialAddress, familyId);
    }
}
