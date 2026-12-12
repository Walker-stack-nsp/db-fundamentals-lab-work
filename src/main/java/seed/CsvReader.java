package seed;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class CsvReader {

    private static final int HEADER_INDEX = 0;

    public List<CsvRecord> read(String resourceName) {
        List<List<String>> rows = new CsvParser(loadText(resourceName)).parse();
        if (rows.isEmpty()) {
            throw new SeedDataException("Seed file is empty: " + resourceName);
        }
        List<String> header = rows.get(HEADER_INDEX);
        List<CsvRecord> records = new ArrayList<>();
        for (List<String> row : rows.subList(HEADER_INDEX + 1, rows.size())) {
            records.add(toRecord(header, row, resourceName));
        }
        return records;
    }

    private CsvRecord toRecord(List<String> header, List<String> row, String resourceName) {
        if (row.size() != header.size()) {
            throw new SeedDataException("Row has " + row.size() + " fields but " + resourceName
                    + " has " + header.size() + " columns: " + row);
        }
        Map<String, String> valuesByColumn = new HashMap<>();
        for (int index = 0; index < header.size(); index++) {
            valuesByColumn.put(header.get(index).trim(), row.get(index));
        }
        return new CsvRecord(valuesByColumn);
    }

    private String loadText(String resourceName) {
        ClassLoader classLoader = CsvReader.class.getClassLoader();
        try (InputStream input = classLoader.getResourceAsStream(resourceName)) {
            if (input == null) {
                throw new SeedDataException("Seed file not found on classpath: " + resourceName);
            }
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new SeedDataException("Could not read seed file: " + resourceName, exception);
        }
    }
}
