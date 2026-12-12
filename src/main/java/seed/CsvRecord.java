package seed;

import java.util.Map;

public final class CsvRecord {

    private final Map<String, String> valuesByColumn;

    public CsvRecord(Map<String, String> valuesByColumn) {
        this.valuesByColumn = Map.copyOf(valuesByColumn);
    }

    public String get(String column) {
        String value = valuesByColumn.get(column);
        if (value == null) {
            throw new SeedDataException("Seed file has no column named " + column);
        }
        return value.trim();
    }

    public boolean isBlank(String column) {
        return get(column).isEmpty();
    }
}
