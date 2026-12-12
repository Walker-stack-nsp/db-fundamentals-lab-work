package db;

import java.util.List;

public record InitializationReport(List<String> createdTables, List<String> existingTables) {

    public InitializationReport {
        createdTables = List.copyOf(createdTables);
        existingTables = List.copyOf(existingTables);
    }
}
