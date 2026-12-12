package seed;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Ids of the reference rows the seed created, looked up by the names used in the seed files.
 */
public final class ReferenceIds {

    private static final int MONEY_SCALE = 2;

    private final Map<String, UUID> staffByName = new HashMap<>();
    private final Map<String, UUID> tutorsByName = new HashMap<>();
    private final Map<String, UUID> subjectsByName = new HashMap<>();
    private final Map<String, UUID> studentsByName = new HashMap<>();
    private final Map<String, UUID> familiesByEmail = new HashMap<>();
    private final Map<BigDecimal, UUID> ratesByAmount = new HashMap<>();

    public void addStaff(String name, UUID id) {
        staffByName.put(name, id);
    }

    public void addTutor(String name, UUID id) {
        tutorsByName.put(name, id);
    }

    public void addSubject(String name, UUID id) {
        subjectsByName.put(name, id);
    }

    public void addStudent(String name, UUID id) {
        studentsByName.put(name, id);
    }

    public void addFamily(String email, UUID id) {
        familiesByEmail.put(emailKey(email), id);
    }

    public void addRate(BigDecimal amount, UUID id) {
        ratesByAmount.put(moneyKey(amount), id);
    }

    public boolean hasStaff(String name) {
        return staffByName.containsKey(name);
    }

    public boolean hasTutor(String name) {
        return tutorsByName.containsKey(name);
    }

    public boolean hasSubject(String name) {
        return subjectsByName.containsKey(name);
    }

    public boolean hasStudent(String name) {
        return studentsByName.containsKey(name);
    }

    public boolean hasFamily(String email) {
        return familiesByEmail.containsKey(emailKey(email));
    }

    public boolean hasRate(BigDecimal amount) {
        return ratesByAmount.containsKey(moneyKey(amount));
    }

    public UUID staff(String name) {
        return require(staffByName.get(name), "staff member", name);
    }

    public UUID tutor(String name) {
        return require(tutorsByName.get(name), "tutor", name);
    }

    public UUID subject(String name) {
        return require(subjectsByName.get(name), "subject", name);
    }

    public UUID student(String name) {
        return require(studentsByName.get(name), "student", name);
    }

    public UUID family(String email) {
        return require(familiesByEmail.get(emailKey(email)), "family", email);
    }

    public UUID rate(BigDecimal amount) {
        return require(ratesByAmount.get(moneyKey(amount)), "rate", amount);
    }

    // The export spells one guardian's email in capitals on one row, and the schema treats emails
    // case-insensitively, so lookups must too.
    private String emailKey(String email) {
        return email.toLowerCase(Locale.ROOT);
    }

    // 60 and 60.00 are the same rate, but BigDecimal treats them as different map keys.
    private BigDecimal moneyKey(BigDecimal amount) {
        return amount.setScale(MONEY_SCALE, RoundingMode.UNNECESSARY);
    }

    private UUID require(UUID id, String kind, Object name) {
        if (id == null) {
            throw new SeedDataException("Seed refers to an unknown " + kind + ": " + name);
        }
        return id;
    }
}
